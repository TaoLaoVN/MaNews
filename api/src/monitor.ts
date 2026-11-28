/**
 * Independent monitoring: a morning report and a "stopped ingesting" alert, both sent to the admin on Telegram.
 *
 * It runs inside the Worker (Cron Triggers) and only looks at the database, so it keeps working when the VPS, the
 * crawler or GitHub are down: that is exactly the case where the crawler cannot report on itself.
 *   - every 15 minutes : health check. The newest article's ingest time is compared with an allowed silence
 *                        (shorter during the day, longer at night). One alert per incident, a reminder every 3 hours,
 *                        and a message when it recovers. Sources that stay silent for 12 hours are handled the same way.
 *   - every day 07:00 VN: report (articles per source, translation backlog, Gemini use, hidden/deleted).
 * Alert state lives in `monitor_state` so an incident is announced once, not every 15 minutes.
 */
import { getForeignQuota, listPausedSources } from './settings.ts';
import type { Env } from './types.ts';
import { retentionDays } from './retention.ts';

// ------------------------------------------------------------------ pure helpers (unit-tested)

const VN_OFFSET_MS = 7 * 3600 * 1000;
const MIN = 60 * 1000;

/** Hour of day (0-23) in Vietnam time. */
export function vnHour(nowMs: number): number {
  return new Date(nowMs + VN_OFFSET_MS).getUTCHours();
}

/** How long (minutes) no new article may appear before it is called a stall: news flows less at night. */
export function allowedSilenceMinutes(hourVn: number): number {
  return hourVn >= 0 && hourVn < 5 ? 180 : 60;
}

/** SQLite `datetime('now')` text ("2026-11-13 04:45:25", UTC) -> epoch ms, or null. */
export function parseSqliteUtc(text: string | null | undefined): number | null {
  if (!text) return null;
  const ms = Date.parse(text.trim().replace(' ', 'T') + 'Z');
  return Number.isFinite(ms) ? ms : null;
}

/** 4 -> "4 phút", 135 -> "2 giờ 15 phút", 1500 -> "1 ngày 1 giờ". */
export function formatAge(totalMinutes: number): string {
  const m = Math.max(0, Math.round(totalMinutes));
  if (m < 60) return `${m} phút`;
  const h = Math.floor(m / 60);
  if (h < 24) return m % 60 ? `${h} giờ ${m % 60} phút` : `${h} giờ`;
  const d = Math.floor(h / 24);
  return h % 24 ? `${d} ngày ${h % 24} giờ` : `${d} ngày`;
}

/** "13/11/2026 07:00" in Vietnam time. */
export function formatVnTime(nowMs: number): string {
  const iso = new Date(nowMs + VN_OFFSET_MS).toISOString();
  return `${iso.slice(8, 10)}/${iso.slice(5, 7)}/${iso.slice(0, 4)} ${iso.slice(11, 16)}`;
}

export type AlertAction = 'alert' | 'remind' | 'recover' | 'none';

/**
 * One incident = one alert. While it lasts, repeat only every `remindEveryMs`. When it ends, say so once.
 * `lastSentMs` is when the previous alert or reminder for this incident was sent.
 */
export function decideAlert(a: {
  problem: boolean;
  wasOpen: boolean;
  lastSentMs: number | null;
  nowMs: number;
  remindEveryMs: number;
}): AlertAction {
  if (a.problem && !a.wasOpen) return 'alert';
  if (a.problem && a.wasOpen) {
    return a.lastSentMs === null || a.nowMs - a.lastSentMs >= a.remindEveryMs ? 'remind' : 'none';
  }
  if (!a.problem && a.wasOpen) return 'recover';
  return 'none';
}

export interface SourceStat {
  id: string;
  name: string;
  active: boolean;
  total: number;
  new24h: number;
  untranslated: number;
}

export interface ReportData {
  nowMs: number;
  total: number;
  newest: string | null;
  perSource: { name: string; n: number }[];
  last24h: number;
  foreign24h: number;
  foreignTranslated24h: number;
  untranslatedBacklog: number;
  untranslatedBySource: { name: string; n: number }[];
  geminiDay: string;
  geminiCalls: number;
  geminiExhausted: boolean;
  hidden: number;
  deleted: number;
  retentionDays: number;
  silentSources: string[];
}

export function formatReport(d: ReportData): string {
  const newestMs = parseSqliteUtc(d.newest);
  const age = newestMs === null ? 'chưa có bài' : `${formatAge((d.nowMs - newestMs) / MIN)} trước`;
  const lines = [
    `Báo cáo sáng MaNews, ${formatVnTime(d.nowMs)}`,
    '',
    `Bài mới trong 24 giờ qua: ${d.last24h}`,
    d.perSource.length ? d.perSource.map((s) => `${s.name} ${s.n}`).join(' · ') : '(chưa có nguồn nào)',
    `Bài nạp gần nhất: ${age}`,
    '',
    `Bài ngoại ngữ nạp 24 giờ qua: ${d.foreign24h}, đã dịch: ${d.foreignTranslated24h}`,
    `Hàng chờ dịch (mọi bài ngoại ngữ chưa dịch): ${d.untranslatedBacklog}`,
  ];
  if (d.untranslatedBySource.length) {
    lines.push(`Chưa dịch theo nguồn: ${d.untranslatedBySource.map((s) => `${s.name} ${s.n}`).join(' · ')}`);
  }
  lines.push(
    `Gemini hôm nay (${d.geminiDay}): ${d.geminiCalls} yêu cầu${d.geminiExhausted ? ', ĐÃ HẾT QUOTA' : ''}`,
    '',
    `Tổng số bài đang lưu: ${d.total}`,
    `Đang ẩn: ${d.hidden} · Đã xóa (${d.retentionDays} ngày): ${d.deleted}`,
  );
  if (d.silentSources.length) {
    lines.push('', `Nguồn im lặng hơn 12 giờ: ${d.silentSources.join(', ')}`);
  }
  return lines.join('\n');
}

export interface StatusData {
  nowMs: number;
  total: number;
  last1h: number;
  newest: string | null;
  sources: SourceStat[];
  untranslated: number;
  hidden: number;
  deleted: number;
  retentionDays: number;
}

/** The /status answer: totals, then every source with its own numbers (times in Vietnam time, UTC+7). */
export function formatStatus(d: StatusData): string {
  const newestMs = parseSqliteUtc(d.newest);
  const newest = newestMs === null
    ? 'chưa có bài'
    : `${formatVnTime(newestMs)} (giờ VN), cách đây ${formatAge((d.nowMs - newestMs) / MIN)}`;
  const lines = [
    `Tình trạng dữ liệu, ${formatVnTime(d.nowMs)} (giờ VN)`,
    '',
    `Tổng số bài: ${d.total} · Bài mới trong 1 giờ qua: ${d.last1h}`,
    `Bài nạp gần nhất: ${newest}`,
    '',
    'Số bài theo nguồn (đang lưu, trong ngoặc là mới trong 24 giờ):',
  ];
  for (const s of d.sources) lines.push(`${s.name}${s.active ? '' : ' (đã tắt)'}: ${s.total} (${s.new24h})`);
  if (d.sources.length === 0) lines.push('(chưa có nguồn nào)');
  lines.push('', `Bài ngoại ngữ chưa dịch: ${d.untranslated}`);
  const waiting = d.sources.filter((s) => s.untranslated > 0).sort((x, y) => y.untranslated - x.untranslated);
  lines.push(...(waiting.length ? waiting.map((s) => `${s.name}: ${s.untranslated}`) : ['Không có bài nào đang chờ dịch']));
  lines.push('', `Đang ẩn: ${d.hidden} · Đã xóa (${d.retentionDays} ngày): ${d.deleted}`);
  return lines.join('\n');
}

// ------------------------------------------------------------------ data access

export const SOURCE_SILENCE_MINUTES = 12 * 60;
const INGEST_REMIND_MS = 3 * 3600 * 1000;
const SOURCE_REMIND_MS = 24 * 3600 * 1000;

async function getState(env: Env, key: string): Promise<{ open: boolean; sentMs: number | null }> {
  const row = await env.DB.prepare('SELECT value, updated_at FROM monitor_state WHERE key = ?')
    .bind(key).first<{ value: string; updated_at: string }>();
  return { open: row?.value === 'open', sentMs: parseSqliteUtc(row?.updated_at) };
}

function stateWrite(env: Env, key: string, open: boolean): D1PreparedStatement {
  return env.DB.prepare(
    `INSERT INTO monitor_state (key, value, updated_at) VALUES (?, ?, datetime('now'))
     ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at`
  ).bind(key, open ? 'open' : 'closed');
}

/** Pacific day label used by the Gemini quota ledger, e.g. "2026-11-12". */
export function pacificDay(nowMs: number): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Los_Angeles' }).format(new Date(nowMs));
}

interface SourceFreshness {
  id: string;
  name: string;
  newest: string | null;
}

async function sourceFreshness(env: Env): Promise<SourceFreshness[]> {
  // With the foreign quota at 0 (/foreign 0) foreign sources are silent on purpose: do not judge them.
  const skipForeign = (await getForeignQuota(env).catch(() => null)) === 0;
  const res = await env.DB.prepare(
    `SELECT s.id AS id, s.name AS name, MAX(a.created_at) AS newest
     FROM sources s LEFT JOIN articles a ON a.source_id = s.id
     WHERE s.is_active = 1${skipForeign ? " AND s.lang = 'vi'" : ''}
     GROUP BY s.id ORDER BY s.name`
  ).all<SourceFreshness>();
  // Sources stopped with /source off are silent on purpose too.
  const paused = await listPausedSources(env).catch(() => [] as string[]);
  return (res.results || []).filter((s) => !paused.includes(s.id));
}

function silentMinutes(newest: string | null, nowMs: number): number {
  const ms = parseSqliteUtc(newest);
  return ms === null ? Number.POSITIVE_INFINITY : (nowMs - ms) / MIN;
}

/** One row per source with its stored articles, the new ones in 24 hours and the foreign ones still untranslated. */
export async function sourceStats(env: Env): Promise<SourceStat[]> {
  const res = await env.DB.prepare(
    `SELECT s.id AS id, s.name AS name, s.is_active AS active, COUNT(a.id) AS total,
            COALESCE(SUM(a.created_at >= datetime('now', '-24 hours')), 0) AS new24h,
            COALESCE(SUM(a.lang IN ('en', 'ru') AND a.title_original IS NULL), 0) AS untranslated
     FROM sources s LEFT JOIN articles a ON a.source_id = s.id
     GROUP BY s.id ORDER BY total DESC, s.name`
  ).all<{ id: string; name: string; active: number; total: number; new24h: number; untranslated: number }>();
  return (res.results || []).map((r) => ({ ...r, active: !!r.active }));
}

export async function loadReportData(env: Env, nowMs: number): Promise<ReportData> {
  const day = pacificDay(nowMs);
  const [stats, totals, gemini, removed, fresh] = await Promise.all([
    sourceStats(env),
    env.DB.prepare(
      `SELECT
         (SELECT COUNT(*) FROM articles) AS total,
         (SELECT MAX(created_at) FROM articles) AS newest,
         (SELECT COUNT(*) FROM articles WHERE created_at >= datetime('now', '-24 hours')) AS last24h,
         (SELECT COUNT(*) FROM articles WHERE created_at >= datetime('now', '-24 hours') AND lang IN ('en', 'ru')) AS foreign24h,
         (SELECT COUNT(*) FROM articles WHERE created_at >= datetime('now', '-24 hours') AND lang IN ('en', 'ru')
            AND title_original IS NOT NULL) AS translated24h,
         (SELECT COUNT(*) FROM articles WHERE lang IN ('en', 'ru') AND title_original IS NULL) AS backlog`
    ).first<{ total: number; newest: string | null; last24h: number; foreign24h: number; translated24h: number; backlog: number }>(),
    env.DB.prepare('SELECT COALESCE(SUM(calls), 0) AS calls, COALESCE(MAX(exhausted), 0) AS ex FROM gemini_usage WHERE day = ?')
      .bind(day).first<{ calls: number; ex: number }>().catch(() => null),
    removedCounts(env),
    sourceFreshness(env),
  ]);
  return {
    nowMs,
    total: totals?.total ?? 0,
    newest: totals?.newest ?? null,
    perSource: stats.filter((s) => s.active).map((s) => ({ name: s.name, n: s.new24h })).sort((x, y) => y.n - x.n),
    last24h: totals?.last24h ?? 0,
    foreign24h: totals?.foreign24h ?? 0,
    foreignTranslated24h: totals?.translated24h ?? 0,
    untranslatedBacklog: totals?.backlog ?? 0,
    untranslatedBySource: stats.filter((s) => s.untranslated > 0).map((s) => ({ name: s.name, n: s.untranslated }))
      .sort((x, y) => y.n - x.n),
    geminiDay: day,
    geminiCalls: gemini?.calls ?? 0,
    geminiExhausted: !!gemini?.ex,
    hidden: removed.hidden,
    deleted: removed.deleted,
    retentionDays: retentionDays(env),
    silentSources: fresh.filter((s) => silentMinutes(s.newest, nowMs) > SOURCE_SILENCE_MINUTES).map((s) => s.name),
  };
}

async function removedCounts(env: Env): Promise<{ hidden: number; deleted: number }> {
  const r = await env.DB.prepare(
    `SELECT COALESCE(SUM(action = 'hidden'), 0) AS hidden, COALESCE(SUM(action = 'deleted'), 0) AS deleted FROM removed_articles`
  ).first<{ hidden: number; deleted: number }>().catch(() => null);
  return { hidden: r?.hidden ?? 0, deleted: r?.deleted ?? 0 };
}

export async function loadStatus(env: Env, nowMs = Date.now()): Promise<StatusData> {
  const [sources, totals, removed] = await Promise.all([
    sourceStats(env),
    env.DB.prepare(
      `SELECT (SELECT COUNT(*) FROM articles) AS total,
              (SELECT COUNT(*) FROM articles WHERE created_at >= datetime('now', '-1 hours')) AS last1h,
              (SELECT MAX(created_at) FROM articles) AS newest,
              (SELECT COUNT(*) FROM articles WHERE lang IN ('en', 'ru') AND title_original IS NULL) AS untranslated`
    ).first<{ total: number; last1h: number; newest: string | null; untranslated: number }>(),
    removedCounts(env),
  ]);
  return {
    nowMs,
    total: totals?.total ?? 0,
    last1h: totals?.last1h ?? 0,
    newest: totals?.newest ?? null,
    sources,
    untranslated: totals?.untranslated ?? 0,
    hidden: removed.hidden,
    deleted: removed.deleted,
    retentionDays: retentionDays(env),
  };
}

export async function buildStatusText(env: Env, nowMs = Date.now()): Promise<string> {
  return formatStatus(await loadStatus(env, nowMs));
}

export async function buildReportText(env: Env, nowMs = Date.now()): Promise<string> {
  return formatReport(await loadReportData(env, nowMs));
}

// ------------------------------------------------------------------ sending

export async function sendToAdmin(env: Env, text: string): Promise<{ sent: boolean; reason?: string }> {
  const token = (env.TELEGRAM_BOT_TOKEN || '').trim();
  const chat = (env.TELEGRAM_ADMIN_CHAT_ID || '').trim();
  if (!token || !chat) return { sent: false, reason: 'chưa cấu hình TELEGRAM_BOT_TOKEN hoặc TELEGRAM_ADMIN_CHAT_ID' };
  try {
    // TELEGRAM_API_BASE exists only so the end-to-end test can point it at a local fake Telegram server.
    const base = (env.TELEGRAM_API_BASE || 'https://api.telegram.org').replace(/\/$/, '');
    const res = await fetch(`${base}/bot${token}/sendMessage`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ chat_id: chat, text: text.slice(0, 4000), disable_web_page_preview: true }),
    });
    return res.ok ? { sent: true } : { sent: false, reason: `Telegram trả HTTP ${res.status}` }; // never log the token or the URL
  } catch {
    return { sent: false, reason: 'không gọi được Telegram' };
  }
}

/** Calls any Telegram Bot API method with the stored token. Never logs the token or the URL. */
export async function callTelegram(env: Env, method: string, payload: unknown): Promise<{ ok: boolean; reason?: string }> {
  const token = (env.TELEGRAM_BOT_TOKEN || '').trim();
  if (!token) return { ok: false, reason: 'chưa cấu hình TELEGRAM_BOT_TOKEN (chạy script cài bot để cất token vào Worker)' };
  try {
    const base = (env.TELEGRAM_API_BASE || 'https://api.telegram.org').replace(/\/$/, '');
    const res = await fetch(`${base}/bot${token}/${method}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    return res.ok ? { ok: true } : { ok: false, reason: `Telegram trả HTTP ${res.status}` };
  } catch {
    return { ok: false, reason: 'không gọi được Telegram' };
  }
}

// ------------------------------------------------------------------ health check

export interface HealthResult {
  stalled: boolean;
  silenceMinutes: number | null;
  allowedMinutes: number;
  silentSources: string[];
  /** What would be sent now (empty = nothing to say). */
  messages: string[];
  sent: boolean | null;
  reason?: string;
}

function stallText(silence: number | null, allowed: number): string {
  const how = silence === null ? 'Chưa có bài nào trong cơ sở dữ liệu.' : `Bài mới nhất được nạp cách đây ${formatAge(silence)}.`;
  return [
    'CẢNH BÁO: hệ thống đã ngừng nạp bài.',
    `${how} Mức cho phép lúc này: ${formatAge(allowed)}.`,
    'Kiểm tra: VPS còn chạy không (cron `manews`), nhật ký /opt/manews/logs/crawler.log, quota và khóa Worker.',
  ].join('\n');
}

/**
 * Evaluates the health, announces new/ongoing/ended incidents and records them. With `apply` false it only looks
 * (used by the /health command and by tests): no message is sent and no state is written.
 */
export async function runHealthCheck(env: Env, nowMs = Date.now(), apply = true): Promise<HealthResult> {
  const hour = vnHour(nowMs);
  const allowed = allowedSilenceMinutes(hour);
  // Until migration 0008 is applied the state table does not exist: say so instead of failing every 15 minutes.
  try {
    await env.DB.prepare('SELECT 1 FROM monitor_state LIMIT 1').first();
  } catch {
    return {
      stalled: false, silenceMinutes: null, allowedMinutes: allowed, silentSources: [], messages: [], sent: null,
      reason: 'thiếu bảng monitor_state: chạy migration 0008_monitor_state.sql',
    };
  }
  const fresh = await sourceFreshness(env);
  const newestAll = fresh.reduce<string | null>((m, s) => (s.newest && (!m || s.newest > m) ? s.newest : m), null);
  const silence = newestAll === null ? null : silentMinutes(newestAll, nowMs);
  const stalled = silence === null || silence > allowed;

  const messages: string[] = [];
  const writes: D1PreparedStatement[] = [];

  const ingestState = await getState(env, 'ingest');
  const ingestAction = decideAlert({
    problem: stalled, wasOpen: ingestState.open, lastSentMs: ingestState.sentMs, nowMs, remindEveryMs: INGEST_REMIND_MS,
  });
  if (ingestAction === 'alert' || ingestAction === 'remind') {
    messages.push((ingestAction === 'remind' ? 'NHẮC LẠI: ' : '') + stallText(silence, allowed));
    writes.push(stateWrite(env, 'ingest', true));
  } else if (ingestAction === 'recover') {
    messages.push('Đã ổn: hệ thống nạp bài trở lại.');
    writes.push(stateWrite(env, 'ingest', false));
  }

  // Sources are only judged while ingest as a whole works (a global stall is already one message).
  const silentSources: string[] = [];
  for (const s of fresh) {
    const silent = silentMinutes(s.newest, nowMs) > SOURCE_SILENCE_MINUTES;
    if (silent) silentSources.push(s.name);
    if (stalled) continue;
    const st = await getState(env, `source:${s.id}`);
    const action = decideAlert({
      problem: silent, wasOpen: st.open, lastSentMs: st.sentMs, nowMs, remindEveryMs: SOURCE_REMIND_MS,
    });
    if (action === 'alert' || action === 'remind') {
      const since = s.newest ? `bài cuối được nạp cách đây ${formatAge(silentMinutes(s.newest, nowMs))}` : 'chưa có bài nào còn lưu';
      messages.push(`${action === 'remind' ? 'NHẮC LẠI: ' : ''}Nguồn ${s.name} im lặng quá 12 giờ (${since}). Kiểm tra RSS hoặc điều khoản của nguồn.`);
      writes.push(stateWrite(env, `source:${s.id}`, true));
    } else if (action === 'recover') {
      messages.push(`Nguồn ${s.name} đã có bài trở lại.`);
      writes.push(stateWrite(env, `source:${s.id}`, false));
    }
  }

  const result: HealthResult = {
    stalled, silenceMinutes: silence, allowedMinutes: allowed, silentSources, messages, sent: null,
  };
  if (!apply || messages.length === 0) return result;

  const out = await sendToAdmin(env, messages.join('\n\n'));
  result.sent = out.sent;
  result.reason = out.reason;
  // Only remember the incident once the admin was really told; otherwise the next run tries again.
  if (out.sent && writes.length) await env.DB.batch(writes);
  return result;
}

export async function runMorningReport(env: Env, nowMs = Date.now()): Promise<{ sent: boolean; reason?: string; text: string }> {
  const text = await buildReportText(env, nowMs);
  const out = await sendToAdmin(env, text);
  return { ...out, text };
}

/** One-line summary for the /health command (no message sent, no state written). */
export async function healthSummary(env: Env, nowMs = Date.now()): Promise<string> {
  const h = await runHealthCheck(env, nowMs, false);
  if (h.reason) return `Giám sát chưa sẵn sàng: ${h.reason}`;
  const age = h.silenceMinutes === null ? 'chưa có bài' : `${formatAge(h.silenceMinutes)} trước`;
  const lines = [
    h.stalled ? 'NGỪNG NẠP BÀI' : 'Đang nạp bài bình thường',
    `Bài nạp gần nhất: ${age} (mức cho phép lúc này: ${formatAge(h.allowedMinutes)})`,
  ];
  if (h.silentSources.length) lines.push(`Nguồn im lặng hơn 12 giờ: ${h.silentSources.join(', ')}`);
  return lines.join('\n');
}
