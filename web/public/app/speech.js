// Đọc bài thành tiếng bằng bộ đọc của trình duyệt (speechSynthesis).
// Phần trên là logic thuần, kiểm thử bằng `node --test`; không đụng DOM khi import.

import { decodeEntities } from "./core.js";

const LANG_TAGS = { vi: "vi-VN", en: "en-US", ru: "ru-RU" };
const LANG_NAMES = { vi: "tiếng Việt", en: "tiếng Anh", ru: "tiếng Nga" };
const MAX_CHUNK = 200;
export const SPEECH_RATES = [
  ["cham", "Chậm", 0.8],
  ["thuong", "Thường", 1],
  ["nhanh", "Nhanh", 1.3],
];

// Chuẩn hoá chữ tiếng Việt trước khi đọc (không đổi chữ hiển thị). Chỉ nhận trường hợp chắc chắn;
// giữ khớp với android/.../ui/common/SpeechNormalizer.kt.
const START = "(?<![\\p{L}\\p{N}])";
const END = "(?![\\p{L}\\p{N}])";
const ABBREVIATIONS = [
  ["TP\\.?\\s?HCM", "Thành phố Hồ Chí Minh"],
  ["TP(?:\\.\\s*|\\s+)(?=\\p{Lu})", "Thành phố ", ""],
  ["UBND", "Ủy ban nhân dân"],
  ["HĐND", "Hội đồng nhân dân"],
  ["TAND", "Tòa án nhân dân"],
  ["VKSND", "Viện kiểm sát nhân dân"],
  ["ĐBQH", "đại biểu Quốc hội"],
  ["GD(?:&|-| và )ĐT", "Giáo dục và Đào tạo"],
  ["GTVT", "Giao thông Vận tải"],
  ["THPT", "trung học phổ thông"],
  ["THCS", "trung học cơ sở"],
  ["BHXH", "bảo hiểm xã hội"],
  ["BHYT", "bảo hiểm y tế"],
  ["CSGT", "cảnh sát giao thông"],
  ["TNGT", "tai nạn giao thông"],
  ["PCCC", "phòng cháy chữa cháy"],
  ["HLV", "huấn luyện viên"],
  ["CLB", "câu lạc bộ"],
  ["CĐV", "cổ động viên"],
  ["ĐTQG", "đội tuyển quốc gia"],
].map(([pattern, spoken, end = END]) => [new RegExp(`${START}(?:${pattern})${end}`, "gu"), spoken]);
// Đơn vị chỉ được đọc rõ khi đứng ngay sau số.
const UNITS = [
  ["km/h", "ki lô mét trên giờ"],
  ["km[2²]", "ki lô mét vuông"],
  ["m[2²]", "mét vuông"],
  ["m[3³]", "mét khối"],
  ["ha", "héc ta"],
  ["USD", "đô la Mỹ"],
].map(([unit, spoken]) => [new RegExp(`(?<=\\d)\\s?(?:${unit})${END}`, "gu"), ` ${spoken}`]);
const KILOMETRE_POST = new RegExp(`${START}[Kk][Mm]\\s?(\\d+)\\+(\\d+)`, "gu");
// "3/12" chỉ là ngày khi đứng sau từ chỉ thời gian; chỗ khác có thể là tỷ số hay phân số.
const DATE = new RegExp(`${START}([Nn]gày|[Ss]áng|[Tt]rưa|[Cc]hiều|[Tt]ối|[Đđ]êm)\\s(0?[1-9]|[12]\\d|3[01])/(0?[1-9]|1[0-2])(?:/(\\d{4}))?(?![\\p{N}/])`, "gu");
const MONTH_AND_YEAR = new RegExp(`${START}([Tt]háng)\\s(0?[1-9]|1[0-2])/(\\d{4})(?![\\p{N}/])`, "gu");

export function normalizeVietnamese(text) {
  let spoken = text
    .normalize("NFC")
    .replace(DATE, (_, word, day, month, year) => `${word} ${Number(day)} tháng ${Number(month)}${year ? ` năm ${year}` : ""}`)
    .replace(MONTH_AND_YEAR, (_, word, month, year) => `${word} ${Number(month)} năm ${year}`)
    .replace(KILOMETRE_POST, "ki lô mét $1 cộng $2");
  for (const [pattern, replacement] of [...ABBREVIATIONS, ...UNITS]) spoken = spoken.replace(pattern, replacement);
  return spoken;
}

/**
 * Những gì người đọc nghe, theo thứ tự trên màn hình: tiêu đề, tóm tắt, điểm nhấn.
 * Đọc đúng phần chữ chính đang hiển thị: tiếng Việt nếu bài đã dịch, nếu chưa thì tiếng gốc.
 */
export function speechSegments(article) {
  const source = LANG_TAGS[article.lang] ? article.lang : "vi";
  const lang = source === "vi" || article.title_original ? "vi" : source;
  return [article.title, ...(article.takeaways ?? []), ...(article.highlights ?? []).map((h) => h.text)]
    .map((line) => decodeEntities(line))
    .map((line) => ({ text: (lang === "vi" ? normalizeVietnamese(line) : line).trim(), lang }))
    .filter((segment) => segment.text);
}

/**
 * Nghe liên tục: bài đứng sau `id` trong danh sách đang xem. Bài nằm ngoài danh sách (mở từ "bài liên quan")
 * thì đọc tiếp từ đầu danh sách.
 */
export function nextInList(list, id) {
  const index = list.indexOf(id);
  return (index >= 0 ? list[index + 1] : list[0]) ?? null;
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
 * `onFinished(id)`: đã đọc hết bài (không gọi khi người đọc bấm dừng).
 * Trả về null nếu trình duyệt không có bộ đọc.
 */
export function createSpeaker({ synth = globalThis.speechSynthesis, Utterance = globalThis.SpeechSynthesisUtterance, onChange, onNotice, onFinished }) {
  if (!synth || !Utterance) return null;
  synth.getVoices(); // danh sách giọng nạp bất đồng bộ: gọi sớm để lúc bấm Nghe đã có
  let activeId = null;
  let session = 0;
  let queue = []; // giữ tham chiếu, nếu không Chrome có thể thu hồi lượt đọc và không báo kết thúc
  let parts = []; // các lượt đọc của bài hiện tại, để đọc tiếp khi đổi tốc độ
  let position = 0;
  let rate = 1;

  function setActive(id) {
    if (id === activeId) return;
    activeId = id;
    onChange(id);
  }

  function stop() {
    session++;
    queue = [];
    parts = [];
    if (activeId !== null) synth.cancel();
    setActive(null);
  }

  function play(id, segments) {
    stop();
    synth.cancel(); // bỏ hàng đợi còn sót lại, vd. từ lần tải trang trước
    const voices = synth.getVoices();
    const missing = new Set();
    const next = [];
    for (const { text, lang } of segments) {
      const voice = pickVoice(voices, lang);
      // Danh sách rỗng nghĩa là trình duyệt không cho biết: cứ đọc theo mã ngôn ngữ.
      if (!voice && voices.length) {
        missing.add(LANG_NAMES[lang]);
        continue;
      }
      for (const chunk of splitText(text)) next.push({ chunk, lang, voice });
    }
    if (missing.size) {
      const names = [...missing].join(", ");
      onNotice(next.length ? `Bỏ qua đoạn ${names} vì trình duyệt chưa có giọng đọc.` : `Trình duyệt này chưa có giọng đọc ${names}.`);
    }
    if (!next.length) return;
    parts = next;
    setActive(id);
    speakFrom(0);
  }

  function speakFrom(start) {
    const mine = session;
    position = start;
    queue = parts.slice(start).map(({ chunk, lang, voice }, offset) => {
      const utterance = new Utterance(chunk);
      utterance.lang = LANG_TAGS[lang];
      utterance.rate = rate;
      if (voice) utterance.voice = voice;
      utterance.onstart = () => {
        if (mine === session) position = start + offset;
      };
      utterance.onerror = (event) => {
        if (mine !== session || event.error === "canceled" || event.error === "interrupted") return;
        stop();
        onNotice("Trình duyệt không đọc được bài này.");
      };
      return utterance;
    });
    queue.at(-1).onend = () => {
      if (mine !== session) return;
      const done = activeId;
      stop();
      onFinished?.(done);
    };
    for (const utterance of queue) synth.speak(utterance);
  }

  /** Đang đọc thì đọc lại đoạn hiện tại với tốc độ mới. */
  function setRate(value) {
    if (value === rate) return;
    rate = value;
    if (activeId === null) return;
    session++;
    synth.cancel();
    speakFrom(position);
  }

  return {
    get activeId() {
      return activeId;
    },
    play,
    setRate,
    stop,
  };
}
