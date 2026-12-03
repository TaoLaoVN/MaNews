// Đọc bài thành tiếng bằng bộ đọc của trình duyệt (speechSynthesis).
// Phần trên là logic thuần, kiểm thử bằng `node --test`; không đụng DOM khi import.

import { decodeEntities } from "./core.js";

const LANG_TAGS = { vi: "vi-VN", en: "en-US", ru: "ru-RU" };
const LANG_NAMES = { vi: "tiếng Việt", en: "tiếng Anh", ru: "tiếng Nga" };
const MAX_CHUNK = 200;

/**
 * Những gì người đọc nghe, theo thứ tự trên màn hình: tiêu đề, tóm tắt, điểm nhấn.
 * Đọc đúng phần chữ chính đang hiển thị: tiếng Việt nếu bài đã dịch, nếu chưa thì tiếng gốc.
 */
export function speechSegments(article) {
  const source = LANG_TAGS[article.lang] ? article.lang : "vi";
  const lang = source === "vi" || article.title_original ? "vi" : source;
  return [article.title, ...(article.takeaways ?? []), ...(article.highlights ?? []).map((h) => h.text)]
    .map((line) => ({ text: decodeEntities(line).trim(), lang }))
    .filter((segment) => segment.text);
}

/** Cắt đoạn dài theo câu rồi theo từ: Chrome hay tự ngắt giữa chừng khi một lượt đọc quá dài. */
export function splitText(text, max = MAX_CHUNK) {
  const chunks = [];
  let current = "";
  for (const sentence of text.split(/(?<=[.!?…;])\s+/)) {
    for (const part of sentence.length > max ? sentence.split(/\s+/) : [sentence]) {
      if (current && current.length + 1 + part.length > max) {
        chunks.push(current);
        current = part;
      } else {
        current = current ? `${current} ${part}` : part;
      }
    }
  }
  if (current) chunks.push(current);
  return chunks;
}

/** Giọng khớp ngôn ngữ, ưu tiên giọng mặc định rồi giọng cài trên máy. */
export function pickVoice(voices, lang) {
  const matching = voices.filter((v) => v.lang.toLowerCase().split(/[-_]/)[0] === lang);
  return matching.find((v) => v.default) ?? matching.find((v) => v.localService) ?? matching[0] ?? null;
}

/**
 * `onChange(id)`: id của bài đang đọc, hoặc null khi im lặng. `onNotice(message)`: lời nhắn cho người đọc.
 * Trả về null nếu trình duyệt không có bộ đọc.
 */
export function createSpeaker({ synth = globalThis.speechSynthesis, Utterance = globalThis.SpeechSynthesisUtterance, onChange, onNotice }) {
  if (!synth || !Utterance) return null;
  synth.getVoices(); // danh sách giọng nạp bất đồng bộ: gọi sớm để lúc bấm Nghe đã có
  let activeId = null;
  let session = 0;
  let queue = []; // giữ tham chiếu, nếu không Chrome có thể thu hồi lượt đọc và không báo kết thúc

  function setActive(id) {
    if (id === activeId) return;
    activeId = id;
    onChange(id);
  }

  function stop() {
    session++;
    queue = [];
    if (activeId !== null) synth.cancel();
    setActive(null);
  }

  function play(id, segments) {
    stop();
    synth.cancel(); // bỏ hàng đợi còn sót lại, vd. từ lần tải trang trước
    const voices = synth.getVoices();
    const missing = new Set();
    const mine = session;
    for (const { text, lang } of segments) {
      const voice = pickVoice(voices, lang);
      // Danh sách rỗng nghĩa là trình duyệt không cho biết: cứ đọc theo mã ngôn ngữ.
      if (!voice && voices.length) {
        missing.add(LANG_NAMES[lang]);
        continue;
      }
      for (const chunk of splitText(text)) {
        const utterance = new Utterance(chunk);
        utterance.lang = LANG_TAGS[lang];
        if (voice) utterance.voice = voice;
        utterance.onerror = (event) => {
          if (mine !== session || event.error === "canceled" || event.error === "interrupted") return;
          stop();
          onNotice("Trình duyệt không đọc được bài này.");
        };
        queue.push(utterance);
      }
    }
    if (missing.size) {
      const names = [...missing].join(", ");
      onNotice(queue.length ? `Bỏ qua đoạn ${names} vì trình duyệt chưa có giọng đọc.` : `Trình duyệt này chưa có giọng đọc ${names}.`);
    }
    if (!queue.length) return;
    queue.at(-1).onend = () => {
      if (mine === session) stop();
    };
    setActive(id);
    for (const utterance of queue) synth.speak(utterance);
  }

  return {
    get activeId() {
      return activeId;
    },
    play,
    stop,
  };
}
