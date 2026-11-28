/**
 * Crawl settings the admin changes from Telegram (/foreign, /source) and the crawler reads before each run.
 *
 * Both live in the key/value table `monitor_state` (migration 0008) under "setting:" keys, so no new migration is
 * needed. /source off only stops fetching: stored articles stay visible. (`sources.is_active = 0`, set by hand in
 * the database, still hides a source's articles and also stops fetching.)
 */
import type { Env } from './types.ts';

export const MAX_FOREIGN_PER_FEED = 10;
/** Used by the crawler while the admin has not chosen a value (crawler/config.py has the same default). */
export const DEFAULT_FOREIGN_PER_FEED = 3;
const FOREIGN_KEY = 'setting:foreign_per_feed';
/** One row per paused source: "setting:source_off:<id>". */
const PAUSED_PREFIX = 'setting:source_off:';

/** A whole number from 0 to MAX_FOREIGN_PER_FEED, or null for anything else. */
export function parseForeignQuota(raw: string | null | undefined): number | null {
  if (!raw || !/^\d{1,2}$/.test(raw)) return null;
  const n = Number(raw);
  return n <= MAX_FOREIGN_PER_FEED ? n : null;
}

/** The admin's choice, or null when never set. */
export async function getForeignQuota(env: Env): Promise<number | null> {
  const row = await env.DB.prepare('SELECT value FROM monitor_state WHERE key = ?')
    .bind(FOREIGN_KEY).first<{ value: string }>();
  return parseForeignQuota(row?.value);
}

export async function setForeignQuota(env: Env, n: number): Promise<void> {
  await env.DB.prepare(
    `INSERT INTO monitor_state (key, value, updated_at) VALUES (?, ?, datetime('now'))
     ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at`
  ).bind(FOREIGN_KEY, String(n)).run();
}

export interface SourceRow {
  id: string;
  name: string;
  lang: string;
  is_active: number;
}

export async function listSources(env: Env): Promise<SourceRow[]> {
  const res = await env.DB.prepare('SELECT id, name, lang, is_active FROM sources ORDER BY name').all<SourceRow>();
  return res.results || [];
}

/** Ids of the sources the admin stopped fetching with /source off. */
export async function listPausedSources(env: Env): Promise<string[]> {
  const res = await env.DB.prepare('SELECT key FROM monitor_state WHERE key LIKE ?')
    .bind(`${PAUSED_PREFIX}%`).all<{ key: string }>();
  return (res.results || []).map((r) => r.key.slice(PAUSED_PREFIX.length));
}

/** Starts or stops fetching a source. Returns its name, or null when there is no source with this id. */
export async function setSourcePaused(env: Env, id: string, paused: boolean): Promise<string | null> {
  const row = await env.DB.prepare('SELECT name FROM sources WHERE id = ?').bind(id).first<{ name: string }>();
  if (!row) return null;
  const statement = paused
    ? `INSERT INTO monitor_state (key, value, updated_at) VALUES (?, '1', datetime('now'))
       ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at`
    : 'DELETE FROM monitor_state WHERE key = ?';
  await env.DB.prepare(statement).bind(PAUSED_PREFIX + id).run();
  return row.name;
}

export function formatSources(sources: SourceRow[], quota: number | null, paused: string[]): string {
  const state = (s: SourceRow) => (!s.is_active ? 'ĐANG ẨN' : paused.includes(s.id) ? 'NGỪNG LẤY' : 'BẬT');
  const line = (s: SourceRow) => `${state(s)}  ${s.id} (${s.name})`;
  return [
    'Báo trong nước:',
    ...sources.filter((s) => s.lang === 'vi').map(line),
    '',
    'Báo nước ngoài:',
    ...sources.filter((s) => s.lang !== 'vi').map(line),
    '',
    `Bài nước ngoài mỗi chuyên mục mỗi lần quét: ${quota ?? `${DEFAULT_FOREIGN_PER_FEED} (mặc định)`}`,
    'Đổi số bài: /foreign 2 (0 = ngừng lấy bài nước ngoài mới)',
    'Ngừng hoặc lấy lại một báo: /source off bbc, /source on bbc (bài đã có vẫn hiển thị)',
  ].join('\n');
}
