import assert from "node:assert/strict";
import { test } from "node:test";
import { createSpeaker, nextInList, normalizeVietnamese, pickVoice, speechSegments, splitText } from "../public/app/speech.js";

test("đọc tiếng Việt khi bài đã dịch, tiếng gốc khi chưa", () => {
  const article = { lang: "en", title: "Tiêu đề &amp; hơn", title_original: "Title", takeaways: ["Ý một", " "], highlights: [{ text: "Điểm nhấn" }] };
  assert.deepEqual(speechSegments(article), [
    { text: "Tiêu đề & hơn", lang: "vi" },
    { text: "Ý một", lang: "vi" },
    { text: "Điểm nhấn", lang: "vi" },
  ]);
  assert.deepEqual(speechSegments({ lang: "ru", title: "Заголовок" }), [{ text: "Заголовок", lang: "ru" }]);
});

test("đọc rõ viết tắt, đơn vị tiếng Việt", () => {
  const cases = [
    ["UBND TP.HCM họp", "Ủy ban nhân dân Thành phố Hồ Chí Minh họp"],
    ["TP Đà Nẵng, TP. Huế và TPHCM", "Thành phố Đà Nẵng, Thành phố Huế và Thành phố Hồ Chí Minh"],
    ["Sở GD&ĐT, HLV của CLB", "Sở Giáo dục và Đào tạo, huấn luyện viên của câu lạc bộ"],
    ["Chạy 120 km/h trên 50m2, giá 3 USD", "Chạy 120 ki lô mét trên giờ trên 50 mét vuông, giá 3 đô la Mỹ"],
    ["Tại Km877+600", "Tại ki lô mét 877 cộng 600"],
    ["Sáng 3/12, ngày 05/01/2027", "Sáng 3 tháng 12, ngày 5 tháng 1 năm 2027"],
    ["tháng 8/2026", "tháng 8 năm 2026"],
  ];
  for (const [written, spoken] of cases) assert.equal(normalizeVietnamese(written), spoken);
  for (const same of ["Tỷ số 3/1", "Có 3/4 số phiếu", "ngày 24/7/365", "MUBNDX", "TP là viết tắt", "nhà hát"]) {
    assert.equal(normalizeVietnamese(same), same);
  }
  assert.deepEqual(speechSegments({ lang: "en", title: "CLB" }), [{ text: "CLB", lang: "en" }]);
});

test("đổi tốc độ khi đang đọc thì đọc tiếp từ đoạn hiện tại", () => {
  const synth = fakeSynth([{ lang: "vi-VN" }]);
  const speaker = createSpeaker({ synth, Utterance, onChange: () => {}, onNotice: assert.fail });
  speaker.play("a", [{ text: "Một", lang: "vi" }, { text: "Hai", lang: "vi" }]);
  synth.spoken[1].onstart();
  speaker.setRate(1.3);
  assert.deepEqual(synth.spoken.slice(2).map((u) => [u.text, u.rate]), [["Hai", 1.3]]);
  synth.spoken[1].onend();
  assert.equal(speaker.activeId, "a");
  synth.spoken[2].onend();
  assert.equal(speaker.activeId, null);
});

test("nghe liên tục: bài kế tiếp trong danh sách", () => {
  assert.equal(nextInList(["a", "b"], "a"), "b");
  assert.equal(nextInList(["a", "b"], "b"), null);
  assert.equal(nextInList(["a", "b"], "x"), "a");
  assert.equal(nextInList([], "x"), null);
});

test("chỉ báo đọc hết bài khi đọc tới cuối, không phải khi bấm dừng", () => {
  const synth = fakeSynth([{ lang: "vi-VN" }]);
  const finished = [];
  const speaker = createSpeaker({ synth, Utterance, onChange: () => {}, onNotice: assert.fail, onFinished: (id) => finished.push(id) });
  speaker.play("a", [{ text: "Một", lang: "vi" }]);
  speaker.stop();
  synth.spoken[0].onend();
  speaker.play("b", [{ text: "Hai", lang: "vi" }]);
  synth.spoken[1].onend();
  assert.deepEqual(finished, ["b"]);
});

test("cắt đoạn dài mà không mất chữ", () => {
  const text = `Câu một. Câu hai dài hơn một chút! ${"từ ".repeat(40)}hết.`;
  const chunks = splitText(text, 30);
  assert.ok(chunks.every((c) => c.length <= 30));
  assert.equal(chunks.join(" "), text);
});

test("chọn giọng theo ngôn ngữ", () => {
  const voices = [{ lang: "en-US", default: true }, { lang: "vi_VN" }, { lang: "vi-VN", localService: true }];
  assert.equal(pickVoice(voices, "vi"), voices[2]);
  assert.equal(pickVoice(voices, "ru"), null);
});

function fakeSynth(voices) {
  const spoken = [];
  return { spoken, getVoices: () => voices, speak: (u) => spoken.push(u), cancel: () => {} };
}
class Utterance {
  constructor(text) {
    this.text = text;
  }
}

test("đọc xong thì về trạng thái im lặng, lượt cũ không làm nhiễu lượt mới", () => {
  const synth = fakeSynth([{ lang: "vi-VN" }]);
  const states = [];
  const speaker = createSpeaker({ synth, Utterance, onChange: (id) => states.push(id), onNotice: assert.fail });
  speaker.play("a", [{ text: "Một", lang: "vi" }]);
  const old = synth.spoken[0];
  speaker.play("b", [{ text: "Hai", lang: "vi" }]);
  old.onend();
  assert.equal(speaker.activeId, "b");
  synth.spoken.at(-1).onend();
  assert.deepEqual(states, ["a", null, "b", null]);
});

test("thiếu giọng đọc thì báo và không đọc", () => {
  const synth = fakeSynth([{ lang: "en-US" }]);
  const notices = [];
  const speaker = createSpeaker({ synth, Utterance, onChange: () => {}, onNotice: (m) => notices.push(m) });
  speaker.play("a", [{ text: "Một", lang: "vi" }]);
  assert.equal(speaker.activeId, null);
  assert.equal(synth.spoken.length, 0);
  assert.deepEqual(notices, ["Trình duyệt này chưa có giọng đọc tiếng Việt."]);
});
