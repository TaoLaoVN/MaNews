import assert from "node:assert/strict";
import { test } from "node:test";
import { createSpeaker, pickVoice, speechSegments, splitText } from "../public/app/speech.js";

test("đọc tiếng Việt khi bài đã dịch, tiếng gốc khi chưa", () => {
  const article = { lang: "en", title: "Tiêu đề &amp; hơn", title_original: "Title", takeaways: ["Ý một", " "], highlights: [{ text: "Điểm nhấn" }] };
  assert.deepEqual(speechSegments(article), [
    { text: "Tiêu đề & hơn", lang: "vi" },
    { text: "Ý một", lang: "vi" },
    { text: "Điểm nhấn", lang: "vi" },
  ]);
  assert.deepEqual(speechSegments({ lang: "ru", title: "Заголовок" }), [{ text: "Заголовок", lang: "ru" }]);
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
