// Run with: npm test   (Node 22.6+ runs TypeScript directly by stripping the types)
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { rankRelated, type RelCandidate } from '../src/related.ts';

function mk(
  id: string,
  title: string,
  category = 'thoi-su',
  lang = 'vi',
  titleOriginal: string | null = null,
  hour = '00'
): RelCandidate {
  return {
    id, source_id: 's', source_name: 'S', title, thumbnail: null,
    published_at: `2026-11-13T${hour}:00:00Z`, lang, category_id: category, title_original: titleOriginal,
  };
}

const rank = (title: string, category: string, cands: RelCandidate[], lang = 'vi', orig: string | null = null) =>
  rankRelated({ title, category, lang, title_original: orig }, cands);
const topicIds = (r: ReturnType<typeof rank>) => r.filter((x) => x.match === 'topic').map((x) => x.id).sort();

test('same topic is matched across categories', () => {
  const cands = [
    mk('a1', 'U23 Việt Nam thắng đậm U23 Thái Lan 3-0', 'the-thao'),
    mk('a2', 'Lịch thi đấu của U23 Việt Nam tại giải Gia Lai', 'the-thao'),
    mk('a3', 'Giá xăng tăng mạnh từ chiều nay', 'kinh-te'),
    mk('a4', 'Nga và Ukraine nối lại đàm phán hòa bình', 'the-gioi'),
  ];
  assert.deepEqual(topicIds(rank('HLV U23 Việt Nam cảm ơn học trò sau chiến thắng U23 Thái Lan', 'the-thao', cands)), ['a1', 'a2']);
});

test('no topic match is topped up with the newest of the same category', () => {
  const cands = [mk('a5', 'Mưa lớn gây sạt lở ở Quảng Ngãi', 'thoi-su', 'vi', null, '06'), mk('a6', 'Giá vàng hôm nay tăng', 'kinh-te')];
  const r = rank('Chuyện lạ về con cá', 'thoi-su', cands);
  assert.deepEqual(r.map((x) => [x.id, x.match]), [['a5', 'category']]);
});

test('years, stopwords and bare dates never relate stories', () => {
  const c = [mk('b1', 'Giải 2026 và của những người', 'kinh-te'), mk('b2', 'Giá USD hôm nay 13.11.2026 tạm nghỉ', 'kinh-te')];
  assert.deepEqual(topicIds(rank('Năm 2026 và của những người', 'kinh-te', c)), []);
  assert.deepEqual(topicIds(rank('Giá vàng hôm nay 13.11.2026 SJC giảm 1 triệu', 'kinh-te', c)), []);
});

test('very common phrases ("đầu tiên", "Việt Nam") do not relate stories on their own', () => {
  const c = [
    mk('g1', 'Bệnh nhân đầu tiên dùng vaccine ung thư của Nga cho kết quả khả quan', 'suc-khoe'),
    mk('g2', 'Daiichi Life Việt Nam kết nối triệu yêu thương hiến máu nhân đạo', 'suc-khoe'),
  ];
  assert.deepEqual(topicIds(rank('Zidane nhận thất bại đầu tiên trên cương vị HLV tuyển Pháp', 'the-thao', c)), []);
  assert.deepEqual(topicIds(rank('Báo Hàn Quốc khó hiểu khi PUBG lao đao sau vụ cấm 2 game thủ Việt Nam', 'the-thao', c)), []);
});

test('real word overlap still matches', () => {
  const r = rank('Giá USD hôm nay tăng mạnh sau chuỗi giảm', 'kinh-te', [mk('g4', 'Giá USD tăng mạnh chuỗi ngày dài', 'kinh-te')]);
  assert.deepEqual(topicIds(r), ['g4']);
});

test('the list is capped at the limit', () => {
  const many = Array.from({ length: 10 }, (_, i) => mk('c' + i, 'đàm phán Nga Ukraine vòng ' + i, 'the-gioi'));
  assert.equal(rankRelated({ title: 'Nga Ukraine đàm phán trực tiếp', category: 'the-gioi', lang: 'vi' }, many, 5).length, 5);
});

test('Vietnamese articles match translated foreign ones but never untranslated foreign titles', () => {
  const c = [
    mk('a1', 'U23 Việt Nam thắng đậm U23 Thái Lan 3-0', 'the-thao'),
    mk('a2', 'U23 Thái Lan thua đậm U23 Việt Nam', 'the-thao', 'ru', 'Тайланд проиграл'),
    mk('a3', 'U23 Thái Lan thua đậm', 'the-thao', 'ru', null),
  ];
  assert.deepEqual(topicIds(rank('HLV U23 Việt Nam cảm ơn học trò sau chiến thắng U23 Thái Lan', 'the-thao', c)), ['a1', 'a2']);
});

test('an untranslated foreign title gets no word matching, only same-language category fallback', () => {
  const c = [
    mk('b1', 'Путин и Мерц встреча в Берлине', 'the-gioi', 'ru'),
    mk('b2', 'Путин Мерц переговоры Берлин', 'the-gioi', 'ru'),
    mk('b3', 'Họp Putin và Merz ở Berlin', 'the-gioi', 'vi'),
  ];
  const r = rank('Путин Мерц встреча Берлин', 'the-gioi', c, 'ru');
  assert.ok(r.length > 0 && r.every((x) => x.match === 'category' && x.lang === 'ru'));
});
