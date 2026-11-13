import { test } from 'node:test';
import assert from 'node:assert/strict';
import { handleTelegramUpdate, isAdminChat, isValidWebhookSecret, parseCommand } from '../src/telegram.ts';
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

test('article ids are validated', () => {
  assert.equal(isValidArticleId('a_0123abcd4567'), true);
  assert.equal(isValidArticleId('../etc/passwd'), false);
  assert.equal(isValidArticleId("a'; DROP TABLE articles;--"), false);
  assert.equal(isValidArticleId(''), false);
  assert.equal(isValidArticleId('x'.repeat(65)), false);
});
