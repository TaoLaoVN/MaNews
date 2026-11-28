import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  BOT_COMMANDS,
  QUICK_KEYBOARD,
  buttonCommand,
  handleTelegramUpdate,
  isAdminChat,
  isValidWebhookSecret,
  parseCommand,
} from '../src/telegram.ts';
import { parseForeignQuota } from '../src/settings.ts';
import { isValidArticleId, normalizeLookupUrl } from '../src/moderation.ts';

// The DB is never reached by these tests: unauthorised or non-command updates are dropped before any query.
const env = { TELEGRAM_ADMIN_CHAT_ID: '42', DB: {} } as never;
const upd = (text: string, id: number | string = 42) => ({ message: { text, chat: { id, type: 'private' } } });

test('parseCommand splits command and arguments', () => {
  assert.deepEqual(parseCommand('/hide a_1 a_2'), { cmd: 'hide', args: ['a_1', 'a_2'] });
  assert.deepEqual(parseCommand('/HIDE@MaNewsBot a_1'), { cmd: 'hide', args: ['a_1'] });
  assert.deepEqual(parseCommand('/find giá   xăng'), { cmd: 'find', args: ['giá', 'xăng'] });
});

test('parseCommand ignores ordinary text', () => {
  assert.equal(parseCommand('hello'), null);
  assert.equal(parseCommand(''), null);
  assert.equal(parseCommand(undefined), null);
  assert.equal(parseCommand('/'), null);
});

test('only the configured admin chat is accepted', () => {
  assert.equal(isAdminChat(upd('/help', 42), env), true);
  assert.equal(isAdminChat(upd('/help', '42'), env), true);
  assert.equal(isAdminChat(upd('/help', 43), env), false);
  assert.equal(isAdminChat({ message: { text: '/help' } }, env), false);
});

test('no configured admin means nobody is accepted', () => {
  assert.equal(isAdminChat(upd('/help', 42), { DB: {} } as never), false);
  assert.equal(isAdminChat(upd('/help', 42), { TELEGRAM_ADMIN_CHAT_ID: '  ', DB: {} } as never), false);
});

test('other chats and plain text get no reply, help is answered', async () => {
  assert.equal(await handleTelegramUpdate(upd('/hide a_1', 7), env), null);
  assert.equal(await handleTelegramUpdate(upd('just chatting'), env), null);
  const reply = await handleTelegramUpdate(upd('/help'), env);
  assert.equal(reply?.method, 'sendMessage');
  assert.equal(reply?.chat_id, 42);
  assert.match(reply!.text, /\/delete/);
});

test('webhook secret: a trailing newline stored by `wrangler secret put` must not break the match', () => {
  const stored = (v: string) => ({ TELEGRAM_WEBHOOK_SECRET: v, DB: {} }) as never;
  assert.equal(isValidWebhookSecret('abc123', stored('abc123')), true);
  assert.equal(isValidWebhookSecret('abc123', stored('abc123\r\n')), true);
  assert.equal(isValidWebhookSecret('abc123\n', stored('abc123')), true);
  assert.equal(isValidWebhookSecret('abc124', stored('abc123')), false);
  assert.equal(isValidWebhookSecret(null, stored('abc123')), false);
  assert.equal(isValidWebhookSecret('', stored('')), false);
  assert.equal(isValidWebhookSecret('abc123', { DB: {} } as never), false);
});

test('pasted article addresses are normalised like the crawler does', () => {
  const n = normalizeLookupUrl('https://VnExpress.net/gia-xang-123.html?utm_source=zalo&fbclid=abc#binh-luan')!;
  assert.ok(n.exact.includes('https://vnexpress.net/gia-xang-123.html'));
  assert.ok(n.exact.includes('https://vnexpress.net/gia-xang-123.html/'));
  assert.equal(n.prefix, 'https://vnexpress.net/gia-xang-123.html');
  assert.ok(!n.exact.some((u) => u.includes('utm_') || u.includes('fbclid') || u.includes('#')));
});

test('a real query parameter is kept, with and without trailing slash', () => {
  const n = normalizeLookupUrl('https://site.test/doc/?id=7&utm_medium=x')!;
  assert.ok(n.exact.includes('https://site.test/doc?id=7'));
  assert.ok(n.exact.includes('https://site.test/doc/?id=7'));
  assert.ok(n.exact.includes('https://site.test/doc'));
});

test('text that is not an http(s) address is not treated as one', () => {
  assert.equal(normalizeLookupUrl('giá vàng hôm nay'), null);
  assert.equal(normalizeLookupUrl('ftp://site.test/a'), null);
  assert.equal(normalizeLookupUrl('javascript:alert(1)'), null);
  assert.equal(normalizeLookupUrl(''), null);
});

test('keyboard buttons stand for their commands, with or without the emoji', () => {
  assert.deepEqual(buttonCommand('📊 Tình trạng'), { cmd: 'status', args: [] });
  assert.deepEqual(buttonCommand('📰 Báo cáo'), { cmd: 'report', args: [] });
  assert.deepEqual(buttonCommand('🩺 Hệ thống'), { cmd: 'health', args: [] });
  assert.deepEqual(buttonCommand('🔎 Tìm bài'), { cmd: 'find', args: [] });
  assert.deepEqual(buttonCommand('❓ Trợ giúp'), { cmd: 'help', args: [] });
  assert.deepEqual(buttonCommand('tình trạng'), { cmd: 'status', args: [] });
  assert.equal(buttonCommand('hello'), null);
  assert.equal(buttonCommand(undefined), null);
});

test('every keyboard button is understood, and delete/hide are not on the keyboard', () => {
  const labels = QUICK_KEYBOARD.keyboard.flat().map((b) => b.text);
  assert.ok(labels.length >= 5);
  for (const l of labels) assert.ok(buttonCommand(l), `button "${l}" maps to no command`);
  for (const l of labels) assert.doesNotMatch(l, /xóa|ẩn|delete|hide/i);
  assert.equal(QUICK_KEYBOARD.is_persistent, true);
});

test('the "/" menu lists valid, unique command names with descriptions', () => {
  const names = BOT_COMMANDS.map((c) => c.command);
  assert.equal(new Set(names).size, names.length);
  for (const c of BOT_COMMANDS) {
    assert.match(c.command, /^[a-z0-9_]{1,32}$/); // Telegram's rule for command names
    assert.ok(c.description.length >= 3 && c.description.length <= 256);
  }
  for (const needed of ['find', 'article', 'hide', 'unhide', 'delete', 'status', 'report', 'health', 'help', 'menu', 'sources', 'foreign', 'source']) {
    assert.ok(names.includes(needed), needed);
  }
});

test('every reply to the admin carries the quick keyboard', async () => {
  const reply = await handleTelegramUpdate(upd('/help'), env);
  assert.deepEqual(reply?.reply_markup, QUICK_KEYBOARD);
  const byButton = await handleTelegramUpdate(upd('❓ Trợ giúp'), env);
  assert.match(byButton!.text, /Lệnh quản trị MaNews/);
  assert.deepEqual(byButton?.reply_markup, QUICK_KEYBOARD);
});

test('the foreign quota only accepts whole numbers from 0 to 10', () => {
  assert.equal(parseForeignQuota('0'), 0);
  assert.equal(parseForeignQuota('10'), 10);
  for (const bad of ['11', '-1', '2.5', 'abc', '', undefined]) assert.equal(parseForeignQuota(bad), null);
});

test('bad /foreign and /source syntax is rejected before touching the database', async () => {
  assert.match((await handleTelegramUpdate(upd('/foreign 99'), env))!.text, /Cú pháp/);
  assert.match((await handleTelegramUpdate(upd('/source bbc'), env))!.text, /Cú pháp/);
  assert.match((await handleTelegramUpdate(upd('/source xoa bbc'), env))!.text, /Cú pháp/);
});

test('article ids are validated', () => {
  assert.equal(isValidArticleId('a_0123abcd4567'), true);
  assert.equal(isValidArticleId('../etc/passwd'), false);
  assert.equal(isValidArticleId("a'; DROP TABLE articles;--"), false);
  assert.equal(isValidArticleId(''), false);
  assert.equal(isValidArticleId('x'.repeat(65)), false);
});
