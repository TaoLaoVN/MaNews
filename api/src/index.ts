import {
  Env,
  IngestRequest,
  CheckUrlsRequest,
  CheckUrlsResponse,
  FeedResponse,
  ArticleDTO,
  HighlightItem,
} from './types';
import { rankRelated, RelCandidate, RelatedArticle } from './related';
import { ModerationAction, moderateArticle } from './moderation';
import { TelegramUpdate, handleTelegramUpdate, isValidWebhookSecret } from './telegram';
import { getForeignQuota, listPausedSources, listSources } from './settings';
import { buildReportText, runHealthCheck, runMorningReport } from './monitor';
import { retentionDays } from './retention';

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

function parseStringList(raw: string | null | undefined): string[] {
  if (!raw) return [];
  try {
    const v = JSON.parse(raw);
    return Array.isArray(v) ? v.filter((x) => typeof x === 'string') : [];
  } catch {
    return [];
  }
}

function oneOf(value: unknown, allowed: string[]): string | null {
  return typeof value === 'string' && allowed.includes(value) ? value : null;
}

function isAuthorized(request: Request, env: Env): boolean {
  const authKey = request.headers.get('X-Ingest-Key');
  return !!env.INGEST_KEY && !!authKey && authKey === env.INGEST_KEY;
}

// ---- Retention: articles older than RETENTION_DAYS (default 3, see retention.ts) are deleted every night ----
const PURGE_CHUNK = 500;       // articles deleted per D1 batch (no bound ids: D1 allows only 100 parameters per query)
const PURGE_MAX_CHUNKS = 40;   // Workers Free allows 50 D1 queries per invocation; the rest waits for the next night

async function purgeExpiredArticles(env: Env, days: number, dryRun: boolean) {
  const cutoff = new Date(Date.now() - days * 86400000).toISOString().slice(0, 19) + 'Z';
  if (dryRun) {
    const r = await env.DB.prepare('SELECT COUNT(*) AS n FROM articles WHERE published_at < ?')
      .bind(cutoff).first<{ n: number }>();
    return { dry_run: true, retention_days: days, cutoff, would_delete: r?.n ?? 0 };
  }
  const expired = `SELECT id FROM articles WHERE published_at < ?1 ORDER BY published_at, id LIMIT ${PURGE_CHUNK}`;
  let deleted = 0;
  let chunks = 0;
  for (; chunks < PURGE_MAX_CHUNKS; chunks++) {
    const res = await env.DB.batch([
      env.DB.prepare(`DELETE FROM highlights WHERE article_id IN (${expired})`).bind(cutoff),
      env.DB.prepare(`DELETE FROM articles WHERE id IN (${expired})`).bind(cutoff),
    ]);
    const n = res[1]?.meta?.changes ?? 0;
    deleted += n;
    if (n < PURGE_CHUNK) { chunks++; break; }
  }
  // Tombstones / hidden marks are only needed while a removed article could still come back (the crawler skips
  // articles older than the retention) or sit in an app cache (the app prunes at the same age).
  await env.DB.prepare("DELETE FROM removed_articles WHERE created_at < datetime('now', '-' || ? || ' days')")
    .bind(Math.max(days, retentionDays(env))).run();
  return { dry_run: false, retention_days: days, cutoff, deleted, chunks };
}

export default {
  async scheduled(controller: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    // The cron strings are the ones in wrangler.jsonc. Anything else (the nightly one) is the retention purge.
    if (controller.cron === '*/15 * * * *') {
      ctx.waitUntil(
        runHealthCheck(env)
          .then((r) => console.log('[health]', JSON.stringify({ stalled: r.stalled, sent: r.sent, reason: r.reason })))
          .catch((e) => console.error('[health] failed', e instanceof Error ? e.message : String(e)))
      );
      return;
    }
    if (controller.cron === '0 0 * * *') {
      ctx.waitUntil(
        runMorningReport(env)
          .then((r) => console.log('[report]', JSON.stringify({ sent: r.sent, reason: r.reason })))
          .catch((e) => console.error('[report] failed', e instanceof Error ? e.message : String(e)))
      );
      return;
    }
    ctx.waitUntil(
      purgeExpiredArticles(env, retentionDays(env), false)
        .then((r) => console.log('[purge]', JSON.stringify(r)))
        .catch((e) => console.error('[purge] failed', e instanceof Error ? e.message : String(e)))
    );
  },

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
        // Critical fix: strictly require configured secret, no public fallback
        if (!env.INGEST_KEY || !authKey || authKey !== env.INGEST_KEY) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }

        const body = (await request.json()) as IngestRequest;
        if (!body || !Array.isArray(body.articles)) {
          return jsonResponse({ error: 'Invalid payload: articles array required' }, 400);
        }

        if (body.articles.length > 20) {
          return jsonResponse({ error: 'Batch too large: max 20 articles per request' }, 400);
        }

        // Validate source_id and category_id
        const validSourcesRes = await env.DB.prepare('SELECT id FROM sources').all<{ id: string }>();
        const validSources = new Set((validSourcesRes.results || []).map((s) => s.id));

        const validCatsRes = await env.DB.prepare('SELECT id FROM categories').all<{ id: string }>();
        const validCats = new Set((validCatsRes.results || []).map((c) => c.id));

        for (const art of body.articles) {
          if (!art.id || !art.url || !art.title || !art.published_at) {
            return jsonResponse({ error: 'Missing required article fields' }, 400);
          }
          if (!validSources.has(art.source_id)) {
            return jsonResponse({ error: `Invalid source_id: ${art.source_id}` }, 400);
          }
          if (!validCats.has(art.category_id)) {
            return jsonResponse({ error: `Invalid category_id: ${art.category_id}` }, 400);
          }
        }

        const statements: D1PreparedStatement[] = [];

        for (const article of body.articles) {
          const clusterId = article.cluster_id || article.id;
          statements.push(
            env.DB.prepare(
              `INSERT INTO articles (id, url, source_id, category_id, title, title_original, thumbnail, lang, published_at, takeaways, takeaways_original, cluster_id, sentiment, impact)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(url) DO UPDATE SET
                 title = excluded.title,
                 title_original = excluded.title_original,
                 thumbnail = excluded.thumbnail,
                 takeaways = excluded.takeaways,
                 takeaways_original = excluded.takeaways_original,
                 cluster_id = COALESCE(articles.cluster_id, excluded.cluster_id),
                 sentiment = COALESCE(excluded.sentiment, articles.sentiment),
                 impact = COALESCE(excluded.impact, articles.impact)`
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
              JSON.stringify(article.takeaways || []),
              article.takeaways_original && article.takeaways_original.length > 0
                ? JSON.stringify(article.takeaways_original)
                : null,
              clusterId,
              // AI output is not guaranteed to match: an unknown value would break the CHECK constraint
              // and with it the whole batch, so it is stored as NULL.
              oneOf(article.sentiment, ['positive', 'negative', 'neutral']),
              oneOf(article.impact, ['high', 'medium', 'low'])
            )
          );

          statements.push(
            env.DB.prepare('DELETE FROM highlights WHERE article_id = ?').bind(article.id)
          );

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

      // 1c. Hide / unhide / delete one article (Internal, protected). Body: {"id": "...", "action": "hide|unhide|delete"}
      if (path === '/internal/moderate' && request.method === 'POST') {
        if (!isAuthorized(request, env)) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }
        const body = (await request.json().catch(() => null)) as { id?: string; action?: string } | null;
        const action = body?.action;
        if (!body?.id || (action !== 'hide' && action !== 'unhide' && action !== 'delete')) {
          return jsonResponse({ error: 'Body must be {"id": "...", "action": "hide|unhide|delete"}' }, 400);
        }
        const result = await moderateArticle(env, body.id, action as ModerationAction);
        return jsonResponse(result, result.ok ? 200 : result.article ? 409 : 404);
      }

      // 1e. Monitoring on demand (Internal, protected). Body: {"kind": "report"|"health", "send": true|false}.
      // send=false (default) only returns what would be sent; send=true really sends it to the admin on Telegram.
      if (path === '/internal/monitor' && request.method === 'POST') {
        if (!isAuthorized(request, env)) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }
        const body = (await request.json().catch(() => null)) as { kind?: string; send?: boolean } | null;
        if (body?.kind === 'report') {
          return jsonResponse(body.send ? await runMorningReport(env) : { text: await buildReportText(env) });
        }
        if (body?.kind === 'health') {
          return jsonResponse(await runHealthCheck(env, Date.now(), body.send === true));
        }
        return jsonResponse({ error: 'Body must be {"kind": "report"|"health", "send": true|false}' }, 400);
      }

      // 1d. Telegram admin bot webhook. The reply is returned as the webhook response (no outbound call, no bot token).
      if (path === '/telegram/webhook' && request.method === 'POST') {
        const secret = request.headers.get('X-Telegram-Bot-Api-Secret-Token');
        if (!isValidWebhookSecret(secret, env)) {
          return jsonResponse({ error: 'Unauthorized' }, 401);
        }
        const update = (await request.json().catch(() => null)) as TelegramUpdate | null;
        const reply = update ? await handleTelegramUpdate(update, env) : null;
        return jsonResponse(reply ?? {}, 200);
      }

      // 1f. Settings chosen from Telegram, read by the crawler before each run (Internal, protected).
      if (path === '/internal/crawl-settings' && request.method === 'GET') {
        if (!isAuthorized(request, env)) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }
        const sources = await listSources(env);
        const paused = await listPausedSources(env).catch(() => [] as string[]);
        return jsonResponse({
          // null = not chosen yet, or monitor_state missing: the crawler then uses its own default
          foreign_per_feed: await getForeignQuota(env).catch(() => null),
          disabled_sources: sources.filter((s) => !s.is_active || paused.includes(s.id)).map((s) => s.id),
        });
      }

      // 2. Check Existing URLs (Internal, protected)
      if (path === '/internal/check-urls' && request.method === 'POST') {
        const authKey = request.headers.get('X-Ingest-Key');
        if (!env.INGEST_KEY || !authKey || authKey !== env.INGEST_KEY) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }

        const body = (await request.json()) as CheckUrlsRequest;
        if (!body || !Array.isArray(body.urls) || body.urls.length === 0) {
          return jsonResponse({ existing_urls: [] });
        }

        // Query URLs in chunks of 45 (the query binds each chunk twice and D1 allows 100 parameters)
        const existingUrls: string[] = [];
        const chunkSize = 45;
        for (let i = 0; i < body.urls.length; i += chunkSize) {
          const chunk = body.urls.slice(i, i + chunkSize);
          const placeholders = chunk.map(() => '?').join(',');
          const res = await env.DB.prepare(
            `SELECT url FROM articles WHERE url IN (${placeholders})
             UNION
             SELECT url FROM removed_articles WHERE url IN (${placeholders})`
          ).bind(...chunk, ...chunk).all<{ url: string }>();

          (res.results || []).forEach((r) => existingUrls.push(r.url));
        }

        const responseData: CheckUrlsResponse = { existing_urls: existingUrls };
        return jsonResponse(responseData);
      }

      // 1b. Retention purge (Internal, protected). Dry run unless ?execute=1. The nightly cron does the real work.
      if (path === '/internal/cleanup' && request.method === 'POST') {
        if (!isAuthorized(request, env)) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }
        const execute = url.searchParams.get('execute') === '1';
        const daysParam = parseInt(url.searchParams.get('days') || '', 10);
        const days = Number.isFinite(daysParam) && daysParam >= 1 ? Math.min(daysParam, 365) : retentionDays(env);
        return jsonResponse(await purgeExpiredArticles(env, days, !execute));
      }

      // 2a. Recent articles for crawler-side clustering & deduplication (Internal, protected)
      if (path === '/internal/recent-articles' && request.method === 'GET') {
        if (!isAuthorized(request, env)) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }
        const since = url.searchParams.get('since');
        const hours = Math.min(Math.max(1, parseInt(url.searchParams.get('hours') || '12', 10) || 12), 48);

        let sql = `
          SELECT id, title, category_id, source_id, published_at, takeaways, cluster_id
          FROM articles
          WHERE takeaways != '[]' AND takeaways != ''
            AND id NOT IN (SELECT id FROM removed_articles)
        `;
        const params: (string | number)[] = [];
        if (since) {
          sql += ' AND published_at >= ?';
          params.push(since);
        } else {
          sql += " AND published_at >= datetime('now', '-' || ? || ' hours')";
          params.push(hours);
        }
        sql += ' ORDER BY published_at DESC LIMIT 300';

        const recentRes = await env.DB.prepare(sql).bind(...params).all<{
          id: string;
          title: string;
          category_id: string;
          source_id: string;
          published_at: string;
          takeaways: string;
          cluster_id: string | null;
        }>();

        return jsonResponse({
          articles: (recentRes.results || []).map((r) => ({
            id: r.id,
            title: r.title,
            category_id: r.category_id,
            source_id: r.source_id,
            published_at: r.published_at,
            takeaways: parseStringList(r.takeaways),
            cluster_id: r.cluster_id || r.id,
          })),
        });
      }

      // 2b. English/Russian articles still waiting for a Gemini translation (Internal, protected).
      // Untranslated foreign article == lang 'en'|'ru' with no title_original (text is still in the source language).
      if (path === '/internal/pending-translation' && request.method === 'GET') {
        if (!isAuthorized(request, env)) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }
        const limit = Math.min(Math.max(1, parseInt(url.searchParams.get('limit') || '10', 10) || 10), 30);

        // Articles whose Gemini translation already failed `max_failures` times are left alone, so a
        // few stubborn articles cannot keep eating quota (and block newer ones) on every run.
        const maxFailures = Math.min(Math.max(1, parseInt(url.searchParams.get('max_failures') || '3', 10) || 3), 10);

        type PendingRow = {
          id: string; url: string; source_id: string; category_id: string; title: string;
          thumbnail: string | null; lang: string; published_at: string; takeaways: string;
        };
        const baseSql = (failureFilter: string) =>
          `SELECT a.id, a.url, a.source_id, a.category_id, a.title, a.thumbnail, a.lang,
                  a.published_at, a.takeaways
           FROM articles a
           JOIN sources s ON a.source_id = s.id
           WHERE a.lang IN ('en', 'ru') AND a.title_original IS NULL AND s.is_active = 1
             AND a.takeaways != '[]' AND a.takeaways != ''
             AND a.id NOT IN (SELECT id FROM removed_articles)${failureFilter}
           ORDER BY a.published_at DESC
           LIMIT ?`;

        let pendingRes;
        try {
          pendingRes = await env.DB.prepare(baseSql(' AND a.translate_failures < ?'))
            .bind(maxFailures, limit).all<PendingRow>();
        } catch {
          // translate_failures column not migrated yet: still serve pending articles (no failure cap).
          pendingRes = await env.DB.prepare(baseSql('')).bind(limit).all<PendingRow>();
        }

        const rows = pendingRes.results || [];
        const hMap: Record<string, { text: string; type: string }[]> = {};
        if (rows.length > 0) {
          const ph = rows.map(() => '?').join(',');
          const hRes = await env.DB.prepare(
            `SELECT article_id, text, type FROM highlights WHERE article_id IN (${ph}) ORDER BY order_index ASC`
          ).bind(...rows.map((r) => r.id)).all<{ article_id: string; text: string; type: string }>();
          (hRes.results || []).forEach((h) => {
            (hMap[h.article_id] ||= []).push({ text: h.text, type: h.type });
          });
        }

        return jsonResponse({
          articles: rows.map((r) => ({
            id: r.id,
            url: r.url,
            source_id: r.source_id,
            category_id: r.category_id,
            title: r.title,
            thumbnail: r.thumbnail,
            lang: r.lang,
            published_at: r.published_at,
            takeaways: parseStringList(r.takeaways),
            highlights: hMap[r.id] || [],
          })),
        });
      }

      // 2b'. Count a failed Gemini translation attempt per article (Internal, protected).
      if (path === '/internal/translation-failed' && request.method === 'POST') {
        if (!isAuthorized(request, env)) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }
        const body = (await request.json()) as { ids?: unknown };
        const ids = Array.isArray(body?.ids)
          ? body.ids.filter((x): x is string => typeof x === 'string' && x.length > 0 && x.length <= 64).slice(0, 30)
          : [];
        if (ids.length === 0) {
          return jsonResponse({ error: 'ids (non-empty string array) required' }, 400);
        }
        try {
          const ph = ids.map(() => '?').join(',');
          await env.DB.prepare(
            `UPDATE articles SET translate_failures = translate_failures + 1
             WHERE id IN (${ph}) AND title_original IS NULL`
          ).bind(...ids).run();
          return jsonResponse({ success: true, counted: ids.length });
        } catch (e) {
          // Column not migrated yet; the crawler treats this as "no failure tracking available".
          return jsonResponse({ error: 'translate_failures unavailable', detail: String(e) }, 503);
        }
      }

      // 2c. Gemini daily quota ledger (Internal, protected). The crawler runs on stateless CI,
      // so call counts per quota day are kept here to stay under the free-tier daily limit.
      if (path === '/internal/gemini-usage') {
        if (!isAuthorized(request, env)) {
          return jsonResponse({ error: 'Unauthorized: Invalid or missing X-Ingest-Key' }, 401);
        }
        try {
          // One row per quota day and API key. The `day` column holds "YYYY-MM-DD" (no key) or
          // "YYYY-MM-DD#<key_id>" (key_id = short hash of the key, never the key), so no schema change is needed.
          const rowId = (day: string, keyId: string | null | undefined): string | null => {
            if (!day || !/^\d{4}-\d{2}-\d{2}$/.test(day)) return null;
            if (keyId == null || keyId === '') return day;
            return /^[0-9a-f]{8,32}$/.test(keyId) ? `${day}#${keyId}` : null;
          };

          if (request.method === 'GET') {
            const day = url.searchParams.get('day') || '';
            const id = rowId(day, url.searchParams.get('key_id'));
            if (!id) {
              return jsonResponse({ error: 'day=YYYY-MM-DD (and optional hex key_id) required' }, 400);
            }
            const row = await env.DB.prepare(
              'SELECT calls, exhausted FROM gemini_usage WHERE day = ?'
            ).bind(id).first<{ calls: number; exhausted: number }>();
            return jsonResponse({ day, calls: row?.calls ?? 0, exhausted: (row?.exhausted ?? 0) === 1 });
          }
          if (request.method === 'POST') {
            const body = (await request.json()) as {
              day?: string; key_id?: string; add_calls?: number; exhausted?: boolean;
            };
            const id = rowId(body?.day ?? '', body?.key_id);
            if (!id) {
              return jsonResponse({ error: 'day=YYYY-MM-DD (and optional hex key_id) required' }, 400);
            }
            const add = Math.min(Math.max(0, Math.floor(Number(body.add_calls) || 0)), 100);
            await env.DB.prepare(
              `INSERT INTO gemini_usage (day, calls, exhausted) VALUES (?, ?, ?)
               ON CONFLICT(day) DO UPDATE SET
                 calls = calls + excluded.calls,
                 exhausted = MAX(exhausted, excluded.exhausted)`
            ).bind(id, add, body.exhausted ? 1 : 0).run();
            const row = await env.DB.prepare(
              'SELECT calls, exhausted FROM gemini_usage WHERE day = ?'
            ).bind(id).first<{ calls: number; exhausted: number }>();
            return jsonResponse({ day: body.day, calls: row?.calls ?? 0, exhausted: (row?.exhausted ?? 0) === 1 });
          }
        } catch (e) {
          // Table not migrated yet: tell the crawler so it falls back to a conservative per-run cap.
          return jsonResponse({ error: 'gemini_usage unavailable', detail: String(e) }, 503);
        }
      }

      // 3. Feed Endpoint (Public, Edge cached via Cache API for 5 mins)
      if (path === '/feed' && request.method === 'GET') {
        const cache = caches.default;
        const cacheKey = new Request(url.toString(), request);
        const cachedRes = await cache.match(cacheKey);
        if (cachedRes) {
          return cachedRes;
        }

        const category = url.searchParams.get('category');
        const cursor = url.searchParams.get('cursor'); // format: "<published_at>|<id>"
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
          const res = jsonResponse(emptyResponse, 200, 300);
          ctx.waitUntil(cache.put(cacheKey, res.clone()));
          return res;
        }

        const placeholders = activeSources.map(() => '?').join(',');
        const queryParams: (string | number)[] = [...activeSources];
        const whereClauses = [
          `a.source_id IN (${placeholders})`,
          "a.takeaways != '[]'",
          "a.takeaways != ''",
          "(a.cluster_id IS NULL OR a.cluster_id = a.id)",
          "a.id NOT IN (SELECT id FROM removed_articles)"
        ];

        if (category) {
          whereClauses.push('a.category_id = ?');
          queryParams.push(category);
        }

        if (lang) {
          whereClauses.push('a.lang = ?');
          queryParams.push(lang);
        }

        // Composite cursor to prevent skipping articles with identical published_at
        if (cursor) {
          const [cursorDate, cursorId] = cursor.split('|');
          if (cursorDate && cursorId) {
            whereClauses.push('(a.published_at < ? OR (a.published_at = ? AND a.id < ?))');
            queryParams.push(cursorDate, cursorDate, cursorId);
          } else {
            whereClauses.push('a.published_at < ?');
            queryParams.push(cursor);
          }
        }

        queryParams.push(limit + 1);

        const sql = `
          SELECT 
            a.id, a.url, a.title, a.title_original, a.thumbnail, a.lang,
            a.published_at, a.takeaways, a.takeaways_original, a.cluster_id, a.category_id as category,
            a.sentiment, a.impact,
            s.id as source_id, s.name as source
          FROM articles a
          JOIN sources s ON a.source_id = s.id
          WHERE ${whereClauses.join(' AND ')}
          ORDER BY a.published_at DESC, a.id DESC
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
          takeaways_original: string | null;
          cluster_id: string | null;
          category: string;
          source_id: string;
          source: string;
          sentiment: 'positive' | 'negative' | 'neutral' | null;
          impact: 'high' | 'medium' | 'low' | null;
        }>();

        const rows = articlesRes.results || [];
        const hasMore = rows.length > limit;
        const pageRows = hasMore ? rows.slice(0, limit) : rows;
        const nextCursor =
          hasMore && pageRows.length > 0
            ? `${pageRows[pageRows.length - 1].published_at}|${pageRows[pageRows.length - 1].id}`
            : null;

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

        // Fetch related sources for topic clusters (Google News style grouping)
        const clusterIds = pageRows
          .map((r) => r.cluster_id || r.id)
          .filter((c, idx, arr) => arr.indexOf(c) === idx);

        const relatedMap: Record<string, { id: string; source_id: string; source_name: string; title: string; url: string; published_at: string }[]> = {};
        if (clusterIds.length > 0) {
          const cPlaceholders = clusterIds.map(() => '?').join(',');
          const relSql = `
            SELECT a.id, a.cluster_id, a.source_id, s.name as source_name, a.title, a.url, a.published_at
            FROM articles a
            JOIN sources s ON a.source_id = s.id
            WHERE a.cluster_id IN (${cPlaceholders}) AND a.id != a.cluster_id AND s.is_active = 1
              AND a.id NOT IN (SELECT id FROM removed_articles)
            ORDER BY a.published_at DESC
          `;
          try {
            const relRes = await env.DB.prepare(relSql).bind(...clusterIds).all<{
              id: string;
              cluster_id: string;
              source_id: string;
              source_name: string;
              title: string;
              url: string;
              published_at: string;
            }>();

            (relRes.results || []).forEach((rel) => {
              if (!relatedMap[rel.cluster_id]) {
                relatedMap[rel.cluster_id] = [];
              }
              relatedMap[rel.cluster_id].push({
                id: rel.id,
                source_id: rel.source_id,
                source_name: rel.source_name,
                title: rel.title,
                url: rel.url,
                published_at: rel.published_at,
              });
            });
          } catch {
            // Cluster column not migrated yet: gracefully ignore
          }
        }

        const formattedArticles: ArticleDTO[] = pageRows.map((r) => {
          let takeawaysList: string[] = [];
          try {
            takeawaysList = JSON.parse(r.takeaways);
          } catch {
            takeawaysList = [];
          }
          const cid = r.cluster_id || r.id;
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
            takeaways_original: parseStringList(r.takeaways_original),
            cluster_id: cid,
            sentiment: r.sentiment,
            impact: r.impact,
            related_sources: relatedMap[cid] || [],
            highlights: highlightsMap[r.id] || [],
          };
        });

        // The app drops these from its local cache (first page only: one extra query per refresh).
        let removedIds: string[] | undefined;
        if (!cursor) {
          try {
            const rr = await env.DB.prepare(
              "SELECT id FROM removed_articles WHERE created_at >= datetime('now', '-' || ? || ' days') ORDER BY created_at DESC LIMIT 500"
            ).bind(retentionDays(env)).all<{ id: string }>();
            removedIds = (rr.results || []).map((r) => r.id);
          } catch {
            // table not migrated yet
          }
        }

        const feedResponse: FeedResponse = {
          articles: formattedArticles,
          next_cursor: nextCursor,
          active_sources: activeSources,
          removed_ids: removedIds,
        };

        const res = jsonResponse(feedResponse, 200, 300);
        ctx.waitUntil(cache.put(cacheKey, res.clone()));
        return res;
      }

      // 4. Single Article Endpoint (Edge cached)
      const articleMatch = path.match(/^\/articles\/([^/]+)$/);
      if (articleMatch && request.method === 'GET') {
        const cache = caches.default;
        const cacheKey = new Request(url.toString(), request);
        const cachedRes = await cache.match(cacheKey);
        if (cachedRes) {
          return cachedRes;
        }

        const articleId = articleMatch[1];
        let artRes: {
          id: string;
          url: string;
          title: string;
          title_original: string | null;
          thumbnail: string | null;
          lang: string;
          published_at: string;
          takeaways: string;
          takeaways_original: string | null;
          cluster_id?: string | null;
          category: string;
          source_id: string;
          source: string;
          sentiment?: 'positive' | 'negative' | 'neutral' | null;
          impact?: 'high' | 'medium' | 'low' | null;
          is_active: number;
        } | null = null;

        try {
          artRes = await env.DB.prepare(
            `SELECT 
               a.id, a.url, a.title, a.title_original, a.thumbnail, a.lang, 
               a.published_at, a.takeaways, a.takeaways_original, a.cluster_id, a.category_id as category,
               a.sentiment, a.impact,
               s.id as source_id, s.name as source, s.is_active
             FROM articles a
             JOIN sources s ON a.source_id = s.id
             WHERE a.id = ? AND a.takeaways != '[]' AND a.takeaways != ''
               AND a.id NOT IN (SELECT id FROM removed_articles)`
          ).bind(articleId).first();
        } catch {
          // Fallback if cluster_id column not migrated yet
          artRes = await env.DB.prepare(
            `SELECT 
               a.id, a.url, a.title, a.title_original, a.thumbnail, a.lang, 
               a.published_at, a.takeaways, a.takeaways_original, a.category_id as category,
               s.id as source_id, s.name as source, s.is_active
             FROM articles a
             JOIN sources s ON a.source_id = s.id
             WHERE a.id = ? AND a.takeaways != '[]' AND a.takeaways != ''
               AND a.id NOT IN (SELECT id FROM removed_articles)`
          ).bind(articleId).first();
        }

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

        const cid = artRes.cluster_id || artRes.id;
        let relatedSources: { id: string; source_id: string; source_name: string; title: string; url: string; published_at: string }[] = [];
        try {
          const relRes = await env.DB.prepare(
            `SELECT a.id, a.source_id, s.name as source_name, a.title, a.url, a.published_at
             FROM articles a
             JOIN sources s ON a.source_id = s.id
             WHERE a.cluster_id = ? AND a.id != ? AND s.is_active = 1
               AND a.id NOT IN (SELECT id FROM removed_articles)
             ORDER BY a.published_at DESC`
          ).bind(cid, artRes.id).all<{
            id: string;
            source_id: string;
            source_name: string;
            title: string;
            url: string;
            published_at: string;
          }>();
          relatedSources = relRes.results || [];
        } catch {
          // Cluster column not migrated yet
        }

        // "Bài liên quan": other recent stories on the same topic (title match), topped up from the same category.
        let relatedArticles: RelatedArticle[] = [];
        try {
          const candRes = await env.DB.prepare(
            `SELECT a.id, a.source_id, s.name AS source_name, a.title, a.thumbnail, a.published_at, a.lang,
                    a.category_id, a.title_original
             FROM articles a
             JOIN sources s ON a.source_id = s.id
             WHERE a.id != ? AND s.is_active = 1 AND a.takeaways != '[]' AND a.takeaways != ''
               AND a.id NOT IN (SELECT id FROM removed_articles)
               AND (a.cluster_id IS NULL OR (a.cluster_id = a.id AND a.cluster_id != ?))
             ORDER BY a.published_at DESC LIMIT 120`
          ).bind(artRes.id, cid).all<RelCandidate>();
          // Topic matches come from the newest stories of every category. The same-category filler is queried
          // on its own: a sparse category (e.g. "Chuyện lạ") would otherwise be pushed out of those 120 rows.
          const candidates: RelCandidate[] = candRes.results || [];
          const catRes = await env.DB.prepare(
            `SELECT a.id, a.source_id, s.name AS source_name, a.title, a.thumbnail, a.published_at, a.lang,
                    a.category_id, a.title_original
             FROM articles a
             JOIN sources s ON a.source_id = s.id
             WHERE a.category_id = ? AND a.id != ? AND s.is_active = 1 AND a.takeaways != '[]' AND a.takeaways != ''
               AND a.id NOT IN (SELECT id FROM removed_articles)
               AND (a.cluster_id IS NULL OR (a.cluster_id = a.id AND a.cluster_id != ?))
             ORDER BY a.published_at DESC LIMIT 12`
          ).bind(artRes.category, artRes.id, cid).all<RelCandidate>();
          const seen = new Set(candidates.map((c) => c.id));
          for (const c of catRes.results || []) if (!seen.has(c.id)) candidates.push(c);
          relatedArticles = rankRelated(
            { title: artRes.title, category: artRes.category, lang: artRes.lang, title_original: artRes.title_original },
            candidates
          );
        } catch {
          // Related stories are optional: never fail the article because of them
        }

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
          takeaways_original: parseStringList(artRes.takeaways_original),
          cluster_id: cid,
          sentiment: artRes.sentiment,
          impact: artRes.impact,
          related_sources: relatedSources,
          related_articles: relatedArticles,
          highlights: (hRes.results || []).map((h) => ({
            text: h.text,
            text_original: h.text_original,
            type: h.type,
          })),
        };

        const res = jsonResponse(articleDTO, 200, 300);
        ctx.waitUntil(cache.put(cacheKey, res.clone()));
        return res;
      }

      // 5. Sources Endpoint
      if (path === '/sources' && request.method === 'GET') {
        const sourcesRes = await env.DB.prepare(
          'SELECT id, name, url, lang, is_active FROM sources ORDER BY name ASC'
        ).all();
        return jsonResponse(sourcesRes.results || [], 200, 300);
      }

      // 6. Categories Endpoint
      if (path === '/categories' && request.method === 'GET') {
        const catRes = await env.DB.prepare(
          'SELECT id, name, order_index FROM categories ORDER BY order_index ASC'
        ).all();
        return jsonResponse(catRes.results || [], 200, 86400);
      }

      // Healthcheck
      if (path === '/' || path === '/health') {
        return jsonResponse({ status: 'ok', service: 'MaNews API', version: '1.0.0' }, 200);
      }

      // Privacy Policy (Public HTML endpoint for Google Play)
      if (path === '/privacy' && request.method === 'GET') {
        const html = `<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>Chính sách quyền riêng tư - MaNews</title>
  <style>
    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif; line-height: 1.6; color: #333; max-width: 800px; margin: 0 auto; padding: 24px; }
    h1 { color: #D32F2F; border-bottom: 2px solid #eee; padding-bottom: 12px; }
    h2 { color: #1f2937; margin-top: 24px; }
    p, li { font-size: 15px; }
    .contact-box { background: #f8fafc; border-left: 4px solid #D32F2F; padding: 16px; margin: 20px 0; border-radius: 4px; }
  </style>
</head>
<body>
  <h1>Chính Sách Quyền Riêng Tư (Privacy Policy)</h1>
  <p><strong>Ứng dụng:</strong> MaNews - Đọc Báo Thông Minh</p>
  <p><strong>Cập nhật lần cuối:</strong> 13/11/2026</p>
  
  <h2>1. Mục đích và Phạm vi</h2>
  <p>MaNews là ứng dụng tổng hợp tin tức và tóm tắt thông minh. Chúng tôi tôn trọng quyền riêng tư của người dùng và cam kết bảo vệ dữ liệu cá nhân theo đúng các chính sách của Google Play.</p>

  <h2>2. Dữ liệu chúng tôi thu thập</h2>
  <p>MaNews <strong>KHÔNG</strong> thu thập thông tin nhận dạng cá nhân của người dùng:</p>
  <ul>
    <li><strong>Không yêu cầu tài khoản:</strong> bạn dùng toàn bộ tính năng mà không cần đăng nhập hay cung cấp email, số điện thoại.</li>
    <li><strong>Không theo dõi vị trí:</strong> ứng dụng không yêu cầu quyền GPS hay vị trí thiết bị.</li>
    <li><strong>Không truy cập danh bạ, ảnh hay tệp cá nhân.</strong> Ứng dụng chỉ dùng quyền truy cập Internet và xem trạng thái mạng để tải tin.</li>
    <li><strong>Không quảng cáo, không dùng mã quảng cáo (Advertising ID)</strong> và không tích hợp SDK theo dõi hành vi của bên thứ ba.</li>
  </ul>
  <h2>3. Máy chủ và yêu cầu mạng</h2>
  <p>Để tải tin, ứng dụng gửi yêu cầu HTTPS tới máy chủ MaNews chạy trên nền tảng Cloudflare. Như mọi dịch vụ Internet, hạ tầng Cloudflare xử lý địa chỉ IP và thông tin kỹ thuật của yêu cầu để chuyển dữ liệu và chống lạm dụng, theo chính sách của Cloudflare. <strong>Máy chủ MaNews không lưu địa chỉ IP hay mã định danh thiết bị của bạn</strong> và không dùng chúng để nhận diện hay theo dõi bạn. Máy chủ chỉ lưu bản tóm tắt các bài báo công khai, <strong>trong 3 ngày</strong> rồi tự xóa.</p>
  <h2>4. Lưu trữ trên thiết bị của bạn</h2>
  <p>Ứng dụng dùng bộ nhớ trên máy (cơ sở dữ liệu cục bộ và tùy chọn) để lưu tạm các bản tóm tắt giúp đọc khi mất mạng, danh sách bài đã lưu và cài đặt giao diện (chế độ tối, cỡ chữ, ngôn ngữ hiển thị). Các dữ liệu này <strong>chỉ nằm trên máy bạn</strong> và không được gửi cho chúng tôi. Bạn xóa chúng bằng cách xóa dữ liệu ứng dụng trong Cài đặt của Android. Nếu bạn bật sao lưu của Android, hệ điều hành có thể sao lưu dữ liệu ứng dụng vào tài khoản Google của bạn; chúng tôi không truy cập dữ liệu đó.</p>
  <p>Bản APK tải từ trang của MaNews (không qua Google Play) hỏi máy chủ tải về của chúng tôi xem có phiên bản mới khi khởi động và chỉ tải bản cập nhật khi bạn đồng ý; yêu cầu này không kèm dữ liệu cá nhân, máy chủ chỉ thấy thông tin kết nối thông thường như địa chỉ IP.</p>
  <h2>5. Dịch tự động và nội dung do AI tạo</h2>
  <ul>
    <li><strong>Tin trong nước:</strong> các ý chính và câu nổi bật được chọn tự động bằng thuật toán, giữ nguyên văn câu của báo, không dùng AI viết lại.</li>
    <li><strong>Tin quốc tế:</strong> bản dịch tiếng Việt do mô hình AI thực hiện trên máy chủ của chúng tôi từ nội dung bài báo công khai; quá trình này không dùng dữ liệu của bạn. Bản dịch có thể có sai sót, vì vậy ứng dụng ghi rõ và luôn cho xem câu gốc cùng liên kết tới bài đầy đủ.</li>
    <li><strong>Dịch trên máy:</strong> khi chưa có bản dịch từ máy chủ, ứng dụng có thể dùng tính năng dịch trên thiết bị của Google (ML Kit). Gói ngôn ngữ được tải về qua dịch vụ Google Play, việc dịch xảy ra trên máy bạn và nội dung không được gửi cho chúng tôi.</li>
  </ul>
  <h2>6. Bản quyền, nguồn tin và liên kết bên ngoài</h2>
  <p>MaNews chỉ hiển thị vài câu chính của mỗi bài (tối đa 8 câu và không quá 25% số câu của bài), luôn ghi rõ tên báo và có liên kết tới bài gốc. Bản quyền thuộc về các tòa soạn. Khi bạn bấm "Đọc bài gốc", ứng dụng mở trang web của tòa soạn và việc bạn tương tác ở đó tuân theo chính sách riêng của họ.</p>
  <p><strong>Yêu cầu gỡ nội dung:</strong> chủ sở hữu nội dung có thể yêu cầu gỡ một bài hoặc cả nguồn bằng email bên dưới. Chúng tôi xử lý trong vòng 24 giờ; bài bị gỡ biến mất khỏi ứng dụng trong vài phút và khỏi bộ nhớ trên máy người dùng ở lần làm mới tin kế tiếp.</p>
  <h2>7. Quyền trẻ em</h2>
  <p>Ứng dụng của chúng tôi không hướng đến đối tượng trẻ em dưới 13 tuổi và không cố ý thu thập dữ liệu cá nhân của trẻ em.</p>

  <h2>8. Yêu cầu hỗ trợ và Liên hệ</h2>
  <div class="contact-box">
    <p>Nếu bạn có bất kỳ câu hỏi nào về chính sách quyền riêng tư hoặc muốn gửi yêu cầu khiếu nại bản quyền/gỡ nguồn tin, xin vui lòng liên hệ:</p>
    <p><strong>Nhà phát triển:</strong> MaNews Team</p>
    <p><strong>Email liên hệ:</strong> <a href="mailto:mahung09.12@gmail.com">mahung09.12@gmail.com</a></p>
  </div>
</body>
</html>`;
        return new Response(html, {
          headers: {
            'Content-Type': 'text/html; charset=utf-8',
            'Cache-Control': 'public, max-age=3600',
            ...CORS_HEADERS,
          },
        });
      }

      return jsonResponse({ error: 'Not Found' }, 404);
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : String(err);
      return jsonResponse({ error: 'Internal Server Error', message }, 500);
    }
  },
};
