import { Env, IngestRequest, FeedResponse, ArticleDTO, HighlightItem } from './types';

const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, X-Ingest-Key',
};

function jsonResponse(data: unknown, status = 200, cacheSeconds = 0): Response {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json; charset=utf-8',
    ...CORS_HEADERS,
  };
  if (cacheSeconds > 0) {
    headers['Cache-Control'] = `public, max-age=${cacheSeconds}, s-maxage=${cacheSeconds}`;
  } else {
    headers['Cache-Control'] = 'no-store';
  }
  return new Response(JSON.stringify(data), { status, headers });
}

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const url = new URL(request.url);
    const path = url.pathname;

    if (request.method === 'OPTIONS') {
      return new Response(null, { headers: CORS_HEADERS });
    }

    try {
      // 1. Ingest Endpoint (Internal, protected)
      if (path === '/internal/ingest' && request.method === 'POST') {
        const authKey = request.headers.get('X-Ingest-Key');
        const expectedKey = env.INGEST_KEY || 'dev-ingest-secret';
        if (!authKey || authKey !== expectedKey) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }

        const body = (await request.json()) as IngestRequest;
        if (!body || !Array.isArray(body.articles)) {
          return jsonResponse({ error: 'Invalid payload: articles array required' }, 400);
        }

        if (body.articles.length > 20) {
          return jsonResponse({ error: 'Batch too large: max 20 articles per request' }, 400);
        }

        const statements: D1PreparedStatement[] = [];

        for (const article of body.articles) {
          statements.push(
            env.DB.prepare(
              `INSERT INTO articles (id, url, source_id, category_id, title, title_original, thumbnail, lang, published_at, takeaways)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(url) DO UPDATE SET
                 title = excluded.title,
                 title_original = excluded.title_original,
                 thumbnail = excluded.thumbnail,
                 takeaways = excluded.takeaways`
            ).bind(
              article.id,
              article.url,
              article.source_id,
              article.category_id,
              article.title,
              article.title_original ?? null,
              article.thumbnail ?? null,
              article.lang || 'vi',
              article.published_at,
              JSON.stringify(article.takeaways || [])
            )
          );

          // Clear old highlights if updating
          statements.push(
            env.DB.prepare('DELETE FROM highlights WHERE article_id = ?').bind(article.id)
          );

          // Insert new highlights
          if (Array.isArray(article.highlights)) {
            article.highlights.forEach((h, idx) => {
              const highlightId = `${article.id}_h${idx}`;
              statements.push(
                env.DB.prepare(
                  `INSERT INTO highlights (id, article_id, text, text_original, type, order_index)
                   VALUES (?, ?, ?, ?, ?, ?)`
                ).bind(
                  highlightId,
                  article.id,
                  h.text,
                  h.text_original ?? null,
                  h.type || 'general',
                  idx
                )
              );
            });
          }
        }

        if (statements.length > 0) {
          await env.DB.batch(statements);
        }

        return jsonResponse({ success: true, ingested: body.articles.length });
      }

      // 2. Feed Endpoint (Public, cached for 5 mins = 300s)
      if (path === '/feed' && request.method === 'GET') {
        const category = url.searchParams.get('category');
        const cursor = url.searchParams.get('cursor'); // published_at ISO string
        const lang = url.searchParams.get('lang');
        const limitParam = parseInt(url.searchParams.get('limit') || '20', 10);
        const limit = Math.min(Math.max(1, limitParam), 50);

        // Get active sources
        const activeSourcesRes = await env.DB.prepare(
          'SELECT id FROM sources WHERE is_active = 1'
        ).all<{ id: string }>();
        const activeSources = (activeSourcesRes.results || []).map((r) => r.id);

        if (activeSources.length === 0) {
          const emptyResponse: FeedResponse = {
            articles: [],
            next_cursor: null,
            active_sources: [],
          };
          return jsonResponse(emptyResponse, 200, 300);
        }

        // Build query
        const placeholders = activeSources.map(() => '?').join(',');
        const queryParams: (string | number)[] = [...activeSources];
        let whereClauses = [`a.source_id IN (${placeholders})`];

        if (category) {
          whereClauses.push('a.category_id = ?');
          queryParams.push(category);
        }

        if (lang) {
          whereClauses.push('a.lang = ?');
          queryParams.push(lang);
        }

        if (cursor) {
          whereClauses.push('a.published_at < ?');
          queryParams.push(cursor);
        }

        queryParams.push(limit + 1); // fetch +1 to know if there's a next page

        const sql = `
          SELECT 
            a.id, a.url, a.title, a.title_original, a.thumbnail, a.lang, 
            a.published_at, a.takeaways, a.category_id as category,
            s.id as source_id, s.name as source
          FROM articles a
          JOIN sources s ON a.source_id = s.id
          WHERE ${whereClauses.join(' AND ')}
          ORDER BY a.published_at DESC
          LIMIT ?
        `;

        const articlesRes = await env.DB.prepare(sql).bind(...queryParams).all<{
          id: string;
          url: string;
          title: string;
          title_original: string | null;
          thumbnail: string | null;
          lang: string;
          published_at: string;
          takeaways: string;
          category: string;
          source_id: string;
          source: string;
        }>();

        const rows = articlesRes.results || [];
        const hasMore = rows.length > limit;
        const pageRows = hasMore ? rows.slice(0, limit) : rows;
        const nextCursor = hasMore && pageRows.length > 0 ? pageRows[pageRows.length - 1].published_at : null;

        const articleIds = pageRows.map((r) => r.id);
        const highlightsMap: Record<string, HighlightItem[]> = {};

        if (articleIds.length > 0) {
          const hPlaceholders = articleIds.map(() => '?').join(',');
          const hSql = `
            SELECT article_id, text, text_original, type, order_index
            FROM highlights
            WHERE article_id IN (${hPlaceholders})
            ORDER BY order_index ASC
          `;
          const hRes = await env.DB.prepare(hSql).bind(...articleIds).all<{
            article_id: string;
            text: string;
            text_original: string | null;
            type: 'lead' | 'quote' | 'metric' | 'general';
          }>();

          (hRes.results || []).forEach((h) => {
            if (!highlightsMap[h.article_id]) {
              highlightsMap[h.article_id] = [];
            }
            highlightsMap[h.article_id].push({
              text: h.text,
              text_original: h.text_original,
              type: h.type,
            });
          });
        }

        const formattedArticles: ArticleDTO[] = pageRows.map((r) => {
          let takeawaysList: string[] = [];
          try {
            takeawaysList = JSON.parse(r.takeaways);
          } catch {
            takeawaysList = [];
          }
          return {
            id: r.id,
            url: r.url,
            title: r.title,
            title_original: r.title_original,
            source: r.source,
            source_id: r.source_id,
            category: r.category,
            lang: r.lang,
            thumbnail: r.thumbnail,
            published_at: r.published_at,
            takeaways: takeawaysList,
            highlights: highlightsMap[r.id] || [],
          };
        });

        const feedResponse: FeedResponse = {
          articles: formattedArticles,
          next_cursor: nextCursor,
          active_sources: activeSources,
        };

        return jsonResponse(feedResponse, 200, 300);
      }

      // 3. Single Article Endpoint
      const articleMatch = path.match(/^\/articles\/([^/]+)$/);
      if (articleMatch && request.method === 'GET') {
        const articleId = articleMatch[1];
        const artRes = await env.DB.prepare(
          `SELECT 
             a.id, a.url, a.title, a.title_original, a.thumbnail, a.lang, 
             a.published_at, a.takeaways, a.category_id as category,
             s.id as source_id, s.name as source, s.is_active
           FROM articles a
           JOIN sources s ON a.source_id = s.id
           WHERE a.id = ?`
        ).bind(articleId).first<{
          id: string;
          url: string;
          title: string;
          title_original: string | null;
          thumbnail: string | null;
          lang: string;
          published_at: string;
          takeaways: string;
          category: string;
          source_id: string;
          source: string;
          is_active: number;
        }>();

        if (!artRes || artRes.is_active === 0) {
          return jsonResponse({ error: 'Article not found or source inactive' }, 404);
        }

        const hRes = await env.DB.prepare(
          `SELECT text, text_original, type 
           FROM highlights 
           WHERE article_id = ? 
           ORDER BY order_index ASC`
        ).bind(articleId).all<{
          text: string;
          text_original: string | null;
          type: 'lead' | 'quote' | 'metric' | 'general';
        }>();

        let takeawaysList: string[] = [];
        try {
          takeawaysList = JSON.parse(artRes.takeaways);
        } catch {
          takeawaysList = [];
        }

        const articleDTO: ArticleDTO = {
          id: artRes.id,
          url: artRes.url,
          title: artRes.title,
          title_original: artRes.title_original,
          source: artRes.source,
          source_id: artRes.source_id,
          category: artRes.category,
          lang: artRes.lang,
          thumbnail: artRes.thumbnail,
          published_at: artRes.published_at,
          takeaways: takeawaysList,
          highlights: (hRes.results || []).map((h) => ({
            text: h.text,
            text_original: h.text_original,
            type: h.type,
          })),
        };

        return jsonResponse(articleDTO, 200, 300);
      }

      // 4. Sources Endpoint
      if (path === '/sources' && request.method === 'GET') {
        const sourcesRes = await env.DB.prepare(
          'SELECT id, name, url, lang, is_active FROM sources ORDER BY name ASC'
        ).all();
        return jsonResponse(sourcesRes.results || [], 200, 300);
      }

      // 5. Categories Endpoint
      if (path === '/categories' && request.method === 'GET') {
        const catRes = await env.DB.prepare(
          'SELECT id, name, order_index FROM categories ORDER BY order_index ASC'
        ).all();
        return jsonResponse(catRes.results || [], 200, 86400); // 1 day cache
      }

      // Healthcheck
      if (path === '/' || path === '/health') {
        return jsonResponse({ status: 'ok', service: 'MaNews API', version: '1.0.0' }, 200);
      }

      return jsonResponse({ error: 'Not Found' }, 404);
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : String(err);
      return jsonResponse({ error: 'Internal Server Error', message }, 500);
    }
  },
};
