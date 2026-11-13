/**
 * Hide / unhide / delete one article by id, plus lookups for the admin (Telegram bot, POST /internal/moderate).
 *
 * "hide"   : reversible. The article stays in `articles`; a row in `removed_articles` (action 'hidden') makes every
 *            public query skip it.
 * "delete" : permanent. The article and its highlights are deleted; the `removed_articles` row (action 'deleted')
 *            stays as a tombstone so the crawler does not ingest the same URL again.
 * When the article is the head of a topic cluster, the other articles of the cluster become heads of their own,
 * otherwise they would disappear from the feed together with it (the feed only lists cluster heads).
 */
import type { Env } from './types.ts';

export type ModerationAction = 'hide' | 'unhide' | 'delete';
export type ArticleStatus = 'visible' | 'hidden' | 'deleted';

export interface ArticleBrief {
  id: string;
  title: string;
  url: string;
  source_id: string;
  source_name: string;
  category_id: string;
  published_at: string;
  status: ArticleStatus;
}

export interface ModerationResult {
  ok: boolean;
  message: string;
  article?: ArticleBrief;
}

const ID_RE = /^[A-Za-z0-9_-]{1,64}$/;

export function isValidArticleId(id: string): boolean {
  return ID_RE.test(id);
}

interface BriefRow {
  id: string;
  title: string;
  url: string;
  source_id: string;
  source_name: string;
  category_id: string;
  published_at: string;
  removed_action: string | null;
}

function statusOf(action: string | null): ArticleStatus {
  return action === 'hidden' ? 'hidden' : action === 'deleted' ? 'deleted' : 'visible';
}

function toBrief(r: BriefRow): ArticleBrief {
  return {
    id: r.id,
    title: r.title,
    url: r.url,
    source_id: r.source_id,
    source_name: r.source_name,
    category_id: r.category_id,
    published_at: r.published_at,
    status: statusOf(r.removed_action),
  };
}

const BRIEF_SELECT = `SELECT a.id, a.title, a.url, a.source_id, COALESCE(s.name, a.source_id) AS source_name,
                             a.category_id, a.published_at, r.action AS removed_action
                      FROM articles a
                      LEFT JOIN sources s ON s.id = a.source_id
                      LEFT JOIN removed_articles r ON r.id = a.id`;

export async function getArticleBrief(env: Env, id: string): Promise<ArticleBrief | null> {
  const row = await env.DB.prepare(`${BRIEF_SELECT} WHERE a.id = ?`).bind(id).first<BriefRow>();
  if (row) return toBrief(row);

  // Permanently deleted articles only survive as a tombstone.
  const t = await env.DB.prepare(
    'SELECT id, title, url, source_id, action FROM removed_articles WHERE id = ?'
  ).bind(id).first<{ id: string; title: string | null; url: string; source_id: string | null; action: string }>();
  if (!t) return null;
  return {
    id: t.id,
    title: t.title || '',
    url: t.url,
    source_id: t.source_id || '',
    source_name: t.source_id || '',
    category_id: '',
    published_at: '',
    status: statusOf(t.action),
  };
}

export async function findArticles(env: Env, keyword: string, limit = 8): Promise<ArticleBrief[]> {
  const like = '%' + keyword.replace(/[\\%_]/g, (c) => '\\' + c) + '%';
  const res = await env.DB.prepare(
    `${BRIEF_SELECT}
     WHERE a.title LIKE ?1 ESCAPE '\\' OR a.title_original LIKE ?1 ESCAPE '\\'
     ORDER BY a.published_at DESC
     LIMIT ?2`
  ).bind(like, limit).all<BriefRow>();
  return (res.results || []).map(toBrief);
}

function insertRemoved(env: Env, a: ArticleBrief, action: 'hidden' | 'deleted'): D1PreparedStatement {
  return env.DB.prepare(
    `INSERT OR REPLACE INTO removed_articles (id, url, title, source_id, action, created_at)
     VALUES (?, ?, ?, ?, ?, datetime('now'))`
  ).bind(a.id, a.url, a.title, a.source_id, action);
}

/** Other articles of the cluster stop depending on this one as their head. */
function promoteMembers(env: Env, id: string): D1PreparedStatement {
  return env.DB.prepare('UPDATE articles SET cluster_id = id WHERE cluster_id = ? AND id != ?').bind(id, id);
}

export async function moderateArticle(env: Env, id: string, action: ModerationAction): Promise<ModerationResult> {
  if (!isValidArticleId(id)) return { ok: false, message: `ID không hợp lệ: ${id}` };
  const a = await getArticleBrief(env, id);
  if (!a) return { ok: false, message: `Không tìm thấy bài ${id}` };

  if (action === 'hide') {
    if (a.status === 'hidden') return { ok: true, message: 'Bài đã được ẩn từ trước', article: a };
    if (a.status === 'deleted') return { ok: false, message: 'Bài đã bị xóa hẳn từ trước', article: a };
    await env.DB.batch([insertRemoved(env, a, 'hidden'), promoteMembers(env, id)]);
    return { ok: true, message: 'Đã ẩn bài', article: { ...a, status: 'hidden' } };
  }

  if (action === 'unhide') {
    if (a.status === 'deleted') return { ok: false, message: 'Bài đã bị xóa hẳn, không khôi phục được', article: a };
    if (a.status === 'visible') return { ok: false, message: 'Bài đang hiển thị, không cần bỏ ẩn', article: a };
    await env.DB.prepare("DELETE FROM removed_articles WHERE id = ? AND action = 'hidden'").bind(id).run();
    return { ok: true, message: 'Đã bỏ ẩn, bài hiển thị lại', article: { ...a, status: 'visible' } };
  }

  // delete
  if (a.status === 'deleted') return { ok: true, message: 'Bài đã bị xóa từ trước', article: a };
  await env.DB.batch([
    insertRemoved(env, a, 'deleted'),
    promoteMembers(env, id),
    env.DB.prepare('DELETE FROM highlights WHERE article_id = ?').bind(id),
    env.DB.prepare('DELETE FROM articles WHERE id = ?').bind(id),
  ]);
  return { ok: true, message: 'Đã xóa hẳn bài', article: { ...a, status: 'deleted' } };
}

export interface SystemStatus {
  total: number;
  last_hour: number;
  newest: string | null;
  hidden: number;
  deleted: number;
  untranslated: number;
}

export async function systemStatus(env: Env): Promise<SystemStatus> {
  const r = await env.DB.prepare(
    `SELECT
       (SELECT COUNT(*) FROM articles) AS total,
       (SELECT COUNT(*) FROM articles WHERE created_at >= datetime('now', '-1 hours')) AS last_hour,
       (SELECT MAX(created_at) FROM articles) AS newest,
       (SELECT COUNT(*) FROM removed_articles WHERE action = 'hidden') AS hidden,
       (SELECT COUNT(*) FROM removed_articles WHERE action = 'deleted') AS deleted,
       (SELECT COUNT(*) FROM articles WHERE lang IN ('en', 'ru') AND title_original IS NULL) AS untranslated`
  ).first<SystemStatus>();
  return r ?? { total: 0, last_hour: 0, newest: null, hidden: 0, deleted: 0, untranslated: 0 };
}
