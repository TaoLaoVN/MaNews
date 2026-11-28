/**
 * Telegram admin bot, served by the Worker as a webhook (POST /telegram/webhook).
 *
 * Commands are answered by returning the reply as the webhook's JSON response, so answering needs no bot token.
 * The token (TELEGRAM_BOT_TOKEN) is only used by src/monitor.ts to SEND the morning report and alerts.
 * Two checks protect the webhook: the secret token Telegram echoes in a header, and the admin's chat id.
 */
import type { Env } from './types.ts';
// The explicit ".ts" and `type` keywords let Node run the unit tests directly (npm test); the bundler accepts them too.
import {
  type ArticleBrief,
  type ModerationAction,
  findArticles,
  getArticleBrief,
  isValidArticleId,
  moderateArticle,
} from './moderation.ts';
import {
  MAX_FOREIGN_PER_FEED,
  formatSources,
  getForeignQuota,
  listSources,
  parseForeignQuota,
  setForeignQuota,
  listPausedSources,
  setSourcePaused,
} from './settings.ts';
import { buildReportText, buildStatusText, callTelegram, healthSummary } from './monitor.ts';

export interface TelegramUpdate {
  message?: {
    text?: string;
    chat?: { id?: number | string; type?: string };
  };
}

export interface TelegramReply {
  method: 'sendMessage';
  chat_id: number | string;
  text: string;
  disable_web_page_preview: boolean;
  /** The quick-command keyboard shown under the chat box. */
  reply_markup: typeof QUICK_KEYBOARD;
}

const MAX_IDS = 10;
const TELEGRAM_TEXT_LIMIT = 4000; // Telegram rejects messages over 4096 characters

export const HELP_TEXT = [
  'Lệnh quản trị MaNews:',
  '/find <từ khóa hoặc đường dẫn bài báo> : tìm bài, trả về id (dán link bài gốc để tìm theo link)',
  '/article <id> : xem thông tin một bài',
  '/hide <id> [id...] : ẩn bài (khôi phục được bằng /unhide)',
  '/unhide <id> [id...] : bỏ ẩn',
  '/delete <id> [id...] : xóa hẳn (KHÔNG khôi phục được)',
  '/menu : hiện lại bàn phím lệnh nhanh và cập nhật menu lệnh',
  '/status : tình trạng dữ liệu: số bài theo từng nguồn, bài chưa dịch theo nguồn, giờ nạp gần nhất (giờ VN)',
  '/report : báo cáo sáng ngay bây giờ',
  '/health : hệ thống có đang nạp bài không',
  '/sources : danh sách báo đang lấy hay đã ngừng, và số bài nước ngoài mỗi lần quét',
  `/foreign <0-${MAX_FOREIGN_PER_FEED}> : số bài nước ngoài mỗi chuyên mục mỗi lần quét (0 = ngừng lấy)`,
  '/source on|off <mã báo> : lấy lại hoặc ngừng lấy bài của một báo (bài đã có vẫn hiển thị)',
  '',
  `Một lệnh nhận tối đa ${MAX_IDS} id. Bài biến mất khỏi app sau tối đa vài phút (cache) và khỏi bộ nhớ máy người dùng ở lần làm mới tiếp theo.`,
].join('\n');

/**
 * Quick-command keyboard: buttons under the chat box for the commands that need no argument. Pressing one sends its
 * label as an ordinary message, which BUTTON_COMMANDS turns back into the command. Hide/delete are deliberately not
 * buttons: they need an article id and delete cannot be undone.
 */
export const QUICK_KEYBOARD = {
  keyboard: [
    [{ text: '📊 Tình trạng' }, { text: '📰 Báo cáo' }],
    [{ text: '🩺 Hệ thống' }, { text: '🔎 Tìm bài' }],
    [{ text: '🗞 Nguồn tin' }, { text: '❓ Trợ giúp' }],
  ],
  resize_keyboard: true,
  is_persistent: true,
  input_field_placeholder: 'Chọn lệnh nhanh, hoặc gõ /find /hide /delete ...',
};

const BUTTON_COMMANDS: Record<string, string> = {
  'tình trạng': 'status',
  'báo cáo': 'report',
  'hệ thống': 'health',
  'tìm bài': 'find',
  'trợ giúp': 'help',
  'nguồn tin': 'sources',
};

/** Menu shown when the admin types "/": every command with a short description. */
export const BOT_COMMANDS = [
  { command: 'find', description: 'Tìm bài theo từ khóa hoặc link bài báo' },
  { command: 'article', description: 'Xem thông tin một bài theo ID' },
  { command: 'hide', description: 'Ẩn bài (khôi phục được)' },
  { command: 'unhide', description: 'Bỏ ẩn bài' },
  { command: 'delete', description: 'Xóa hẳn bài (không khôi phục được)' },
  { command: 'status', description: 'Tình trạng dữ liệu theo từng nguồn' },
  { command: 'report', description: 'Báo cáo sáng ngay bây giờ' },
  { command: 'health', description: 'Hệ thống có đang nạp bài không' },
  { command: 'sources', description: 'Danh sách báo và cấu hình bài nước ngoài' },
  { command: 'foreign', description: 'Đổi số bài nước ngoài mỗi lần quét (0-10)' },
  { command: 'source', description: 'Ngừng hoặc lấy lại một báo: /source off bbc' },
  { command: 'menu', description: 'Hiện lại bàn phím lệnh nhanh' },
  { command: 'help', description: 'Danh sách lệnh' },
];

/** A keyboard button label ("📊 Tình trạng") as the command it stands for, or null. */
export function buttonCommand(text: string | undefined): { cmd: string; args: string[] } | null {
  if (!text) return null;
  const label = text.replace(/^[^\p{L}\p{N}]+/u, '').trim().toLowerCase(); // drop the leading emoji
  const cmd = BUTTON_COMMANDS[label];
  return cmd ? { cmd, args: [] } : null;
}

export function parseCommand(text: string | undefined): { cmd: string; args: string[] } | null {
  if (!text || text[0] !== '/') return null;
  const [head, ...args] = text.trim().split(/\s+/);
  const cmd = head.slice(1).split('@')[0].toLowerCase(); // "/hide@MyBot" -> "hide"
  return cmd ? { cmd, args } : null;
}

/**
 * Secrets set from a pipe (`$secret | wrangler secret put ...` in PowerShell) often keep a trailing newline, so both
 * sides are trimmed before comparing. A missing or empty configured secret rejects everything.
 */
export function isValidWebhookSecret(provided: string | null, env: Env): boolean {
  const expected = (env.TELEGRAM_WEBHOOK_SECRET || '').trim();
  return !!expected && !!provided && provided.trim() === expected;
}

/** True only for the configured admin chat. A missing configuration means nobody is allowed. */
export function isAdminChat(update: TelegramUpdate, env: Env): boolean {
  const admin = (env.TELEGRAM_ADMIN_CHAT_ID || '').trim();
  const chat = update.message?.chat;
  return !!admin && chat?.id !== undefined && String(chat.id) === admin;
}

const STATUS_LABEL = { visible: 'đang hiển thị', hidden: 'ĐÃ ẨN', deleted: 'ĐÃ XÓA' } as const;

function formatBrief(a: ArticleBrief): string {
  const meta = [a.source_name, a.category_id, a.published_at].filter(Boolean).join(' · ');
  return [`${a.id} [${STATUS_LABEL[a.status]}]`, meta, a.title, a.url].filter(Boolean).join('\n');
}

function clip(text: string): string {
  return text.length <= TELEGRAM_TEXT_LIMIT ? text : text.slice(0, TELEGRAM_TEXT_LIMIT - 3) + '...';
}

async function runModeration(env: Env, action: ModerationAction, ids: string[]): Promise<string> {
  if (ids.length === 0) return `Thiếu id bài. Ví dụ: /${action} a_1234abcd5678`;
  if (ids.length > MAX_IDS) return `Tối đa ${MAX_IDS} id mỗi lệnh.`;
  const lines: string[] = [];
  for (const id of [...new Set(ids)]) {
    const r = await moderateArticle(env, id, action);
    lines.push(`${r.ok ? 'OK' : 'LỖI'}: ${r.message}\n${r.article ? formatBrief(r.article) : id}`);
  }
  return lines.join('\n\n');
}

async function answer(update: TelegramUpdate, env: Env): Promise<string | null> {
  const parsed = parseCommand(update.message?.text) ?? buttonCommand(update.message?.text);
  if (!parsed) return null; // ordinary chat text: stay silent
  const { cmd, args } = parsed;

  switch (cmd) {
    case 'start':
    case 'help':
      return HELP_TEXT;

    case 'menu': {
      // The keyboard comes with every reply. Here the "/" menu is registered too (needs the stored bot token).
      const r = await callTelegram(env, 'setMyCommands', { commands: BOT_COMMANDS });
      return r.ok
        ? 'Đã hiện bàn phím lệnh nhanh và cập nhật menu lệnh (gõ "/" để xem).'
        : `Đã hiện bàn phím lệnh nhanh. Chưa cập nhật được menu "/": ${r.reason}`;
    }

    case 'find': {
      const keyword = args.join(' ').trim();
      if (keyword.length < 2) return 'Nhập từ khóa ít nhất 2 ký tự, hoặc dán đường dẫn bài báo. Ví dụ: /find giá xăng';
      const found = await findArticles(env, keyword, 8);
      if (found.length === 0) {
        return /^https?:\/\//i.test(keyword)
          ? 'Không thấy bài nào có đường dẫn này. Có thể bài chưa được nạp, hoặc đã quá 3 ngày và bị xóa tự động. Thử /find kèm vài từ trong tiêu đề.'
          : `Không có bài nào khớp "${keyword}".`;
      }
      return found.map(formatBrief).join('\n\n');
    }

    case 'article': {
      const id = args[0];
      if (!id || !isValidArticleId(id)) return 'Cú pháp: /article <id>';
      const a = await getArticleBrief(env, id);
      return a ? formatBrief(a) : `Không tìm thấy bài ${id}`;
    }

    case 'hide':
      return runModeration(env, 'hide', args);
    case 'unhide':
      return runModeration(env, 'unhide', args);
    case 'delete':
      return runModeration(env, 'delete', args);

    case 'status':
      return buildStatusText(env);

    case 'sources':
      return formatSources(await listSources(env), await getForeignQuota(env), await listPausedSources(env));

    case 'foreign': {
      if (args.length === 0) return formatSources(await listSources(env), await getForeignQuota(env), await listPausedSources(env));
      const n = args.length === 1 ? parseForeignQuota(args[0]) : null;
      if (n === null) return `Cú pháp: /foreign <số từ 0 đến ${MAX_FOREIGN_PER_FEED}>. Ví dụ: /foreign 2`;
      await setForeignQuota(env, n);
      return n === 0
        ? 'Đã ngừng lấy bài nước ngoài mới, áp dụng từ lần quét kế tiếp. Bài đã có vẫn hiển thị đến khi hết hạn lưu.'
        : `Từ lần quét kế tiếp: tối đa ${n} bài cho mỗi chuyên mục của báo nước ngoài.`;
    }

    case 'source': {
      const [action, id] = args.map((a) => a.toLowerCase());
      if (args.length !== 2 || (action !== 'on' && action !== 'off')) {
        return 'Cú pháp: /source on|off <mã báo>. Ví dụ: /source off bbc. Xem mã báo bằng /sources';
      }
      const name = await setSourcePaused(env, id, action === 'off');
      if (!name) return `Không có báo nào mã "${id}". Xem mã báo bằng /sources`;
      return action === 'on'
        ? `Đã bật ${name}: lấy bài lại từ lần quét kế tiếp.`
        : `Đã ngừng lấy bài mới của ${name}, áp dụng từ lần quét kế tiếp. Bài đã có vẫn hiển thị đến khi hết hạn lưu.`;
    }

    case 'report':
      return buildReportText(env);
    case 'health':
      return healthSummary(env);

    default:
      return 'Lệnh không hợp lệ. Gõ /help để xem danh sách lệnh.';
  }
}

/** Returns the reply to send, or null when the update must be ignored (not the admin, not a command). */
export async function handleTelegramUpdate(update: TelegramUpdate, env: Env): Promise<TelegramReply | null> {
  if (!isAdminChat(update, env)) return null;
  let text: string | null;
  try {
    text = await answer(update, env);
  } catch (e) {
    text = 'Có lỗi khi xử lý lệnh: ' + (e instanceof Error ? e.message : 'không rõ');
  }
  if (text === null) return null;
  return {
    method: 'sendMessage',
    chat_id: update.message!.chat!.id!,
    text: clip(text),
    disable_web_page_preview: true,
    reply_markup: QUICK_KEYBOARD,
  };
}
