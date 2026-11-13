import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  allowedSilenceMinutes,
  decideAlert,
  formatAge,
  formatReport,
  formatVnTime,
  pacificDay,
  parseSqliteUtc,
  vnHour,
  type ReportData,
} from '../src/monitor.ts';

test('Vietnam hour is UTC+7', () => {
  assert.equal(vnHour(Date.parse('2026-11-13T00:00:00Z')), 7);
  assert.equal(vnHour(Date.parse('2026-11-13T17:30:00Z')), 0);
  assert.equal(vnHour(Date.parse('2026-11-13T21:59:00Z')), 4);
  assert.equal(vnHour(Date.parse('2026-11-13T22:00:00Z')), 5);
});

test('night allows a longer silence than the day', () => {
  for (const h of [0, 1, 2, 3, 4]) assert.equal(allowedSilenceMinutes(h), 180, `hour ${h}`);
  for (const h of [5, 6, 12, 18, 23]) assert.equal(allowedSilenceMinutes(h), 60, `hour ${h}`);
});

test('SQLite UTC text is parsed, junk is not', () => {
  assert.equal(parseSqliteUtc('2026-11-13 04:45:25'), Date.parse('2026-11-13T04:45:25Z'));
  assert.equal(parseSqliteUtc(' 2026-11-13 04:45:25 '), Date.parse('2026-11-13T04:45:25Z'));
  assert.equal(parseSqliteUtc(null), null);
  assert.equal(parseSqliteUtc(''), null);
  assert.equal(parseSqliteUtc('not a date'), null);
});

test('ages are written in Vietnamese', () => {
  assert.equal(formatAge(0), '0 phút');
  assert.equal(formatAge(4), '4 phút');
  assert.equal(formatAge(60), '1 giờ');
  assert.equal(formatAge(135), '2 giờ 15 phút');
  assert.equal(formatAge(1440), '1 ngày');
  assert.equal(formatAge(1500), '1 ngày 1 giờ');
  assert.equal(formatAge(-5), '0 phút');
});

test('Vietnam time and Pacific quota day labels', () => {
  assert.equal(formatVnTime(Date.parse('2026-11-13T00:00:00Z')), '13/11/2026 07:00');
  assert.equal(formatVnTime(Date.parse('2026-11-13T20:30:00Z')), '14/11/2026 03:30');
  assert.equal(pacificDay(Date.parse('2026-11-13T05:00:00Z')), '2026-11-12'); // still the 12th in Los Angeles
  assert.equal(pacificDay(Date.parse('2026-11-13T09:00:00Z')), '2026-11-13');
});

const H = 3600 * 1000;
const a = (o: Partial<Parameters<typeof decideAlert>[0]>) =>
  decideAlert({ problem: false, wasOpen: false, lastSentMs: null, nowMs: 100 * H, remindEveryMs: 3 * H, ...o });

test('an incident is announced once, reminded every interval, and closed with a recovery message', () => {
  assert.equal(a({ problem: true, wasOpen: false }), 'alert');
  assert.equal(a({ problem: true, wasOpen: true, lastSentMs: 99 * H }), 'none');          // 1 h after the alert
  assert.equal(a({ problem: true, wasOpen: true, lastSentMs: 98 * H }), 'none');          // 2 h
  assert.equal(a({ problem: true, wasOpen: true, lastSentMs: 97 * H }), 'remind');        // exactly 3 h
  assert.equal(a({ problem: true, wasOpen: true, lastSentMs: null }), 'remind');          // unknown time: say it again
  assert.equal(a({ problem: false, wasOpen: true, lastSentMs: 99 * H }), 'recover');
  assert.equal(a({ problem: false, wasOpen: false }), 'none');
});

const report: ReportData = {
  nowMs: Date.parse('2026-11-13T00:00:00Z'),
  total: 1234,
  newest: '2026-11-12 23:56:00',
  perSource: [{ name: 'VnExpress', n: 98 }, { name: 'Lenta.ru', n: 0 }],
  last24h: 98,
  foreign24h: 40,
  foreignTranslated24h: 12,
  untranslatedBacklog: 780,
  geminiDay: '2026-11-12',
  geminiCalls: 80,
  geminiExhausted: true,
  hidden: 2,
  deleted: 1,
  silentSources: ['Lenta.ru'],
};

test('the morning report carries the numbers the admin needs', () => {
  const t = formatReport(report);
  assert.match(t, /Báo cáo sáng MaNews, 13\/11\/2026 07:00/);
  assert.match(t, /Bài mới trong 24 giờ qua: 98/);
  assert.match(t, /VnExpress 98 · Lenta\.ru 0/);
  assert.match(t, /Bài nạp gần nhất: 4 phút trước/);
  assert.match(t, /đã dịch: 12/);
  assert.match(t, /Hàng chờ dịch .*: 780/);
  assert.match(t, /Gemini hôm nay \(2026-11-12\): 80 yêu cầu, ĐÃ HẾT QUOTA/);
  assert.match(t, /Đang ẩn: 2 · Đã xóa \(7 ngày\): 1/);
  assert.match(t, /Nguồn im lặng hơn 12 giờ: Lenta\.ru/);
});

test('the report stays tidy when nothing is wrong or nothing exists yet', () => {
  const ok = formatReport({ ...report, silentSources: [], geminiExhausted: false });
  assert.doesNotMatch(ok, /im lặng/);
  assert.doesNotMatch(ok, /HẾT QUOTA/);
  const empty = formatReport({ ...report, newest: null, perSource: [], silentSources: [] });
  assert.match(empty, /chưa có bài/);
  assert.match(empty, /chưa có nguồn nào/);
});
