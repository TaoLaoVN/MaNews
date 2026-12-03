// Logic thuần (không đụng DOM) của bản web, kiểm thử bằng `node --test`.

export const CATEGORIES = [
  ["thoi-su", "Thời sự"],
  ["the-gioi", "Thế giới"],
  ["kinh-te", "Kinh tế"],
  ["cong-nghe", "Công nghệ"],
  ["the-thao", "Thể thao"],
  ["giai-tri", "Giải trí"],
  ["suc-khoe", "Sức khỏe"],
  ["chuyen-la", "Chuyện lạ"],
];

export function categoryLabel(raw) {
  const found = CATEGORIES.find(([id]) => id === raw);
  if (found) return found[1];
  const text = String(raw ?? "").replace(/-/g, " ");
  return text.charAt(0).toUpperCase() + text.slice(1);
}

export function relativeTime(iso, now = Date.now()) {
  const time = Date.parse(iso);
  if (Number.isNaN(time)) return "";
  const minutes = Math.floor((now - time) / 60000);
  if (minutes < 1) return "Vừa xong";
  if (minutes < 60) return `${minutes} phút trước`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours} giờ trước`;
  const days = Math.floor(hours / 24);
  if (days < 7) return `${days} ngày trước`;
  return new Date(time).toLocaleDateString("vi-VN");
}

const ENTITIES = { amp: "&", lt: "<", gt: ">", quot: '"', apos: "'", nbsp: " " };

/** Một số nguồn trả về chuỗi còn mã HTML (vd. "&amp;" trong URL ảnh). Kết quả chỉ được gán dạng văn bản. */
export function decodeEntities(text) {
  return String(text ?? "").replace(/&(#x[0-9a-f]+|#\d+|[a-z]+);/gi, (whole, code) => {
    if (code[0] !== "#") return ENTITIES[code.toLowerCase()] ?? whole;
    const point = code[1].toLowerCase() === "x" ? parseInt(code.slice(2), 16) : parseInt(code.slice(1), 10);
    return point <= 0x10ffff ? String.fromCodePoint(point) : whole;
  });
}

/** Chỉ cho phép liên kết http(s); chặn "javascript:", "data:"... đến từ dữ liệu nguồn. */
export function safeUrl(raw) {
  try {
    const url = new URL(decodeEntities(raw));
    return url.protocol === "https:" || url.protocol === "http:" ? url.href : null;
  } catch {
    return null;
  }
}

/** Bỏ dấu tiếng Việt để tìm "bong da" vẫn ra "bóng đá". */
export function fold(text) {
  return String(text ?? "")
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .replace(/đ/g, "d")
    .replace(/Đ/g, "D")
    .toLowerCase();
}

export function matchesQuery(article, query) {
  const needle = fold(query).trim();
  if (!needle) return true;
  const haystack = fold(
    [article.title, article.title_original, article.source, ...(article.takeaways ?? [])].join(" "),
  );
  return needle.split(/\s+/).every((word) => haystack.includes(word));
}

/** Nối trang mới vào danh sách, bỏ bài trùng id. */
export function mergeArticles(current, incoming) {
  const seen = new Set(current.map((a) => a.id));
  return [...current, ...incoming.filter((a) => !seen.has(a.id))];
}

/** Bỏ các bài đã bị quản trị ẩn/xóa (yêu cầu gỡ nội dung). */
export function withoutRemoved(articles, removedIds) {
  if (!removedIds?.length) return articles;
  const removed = new Set(removedIds);
  return articles.filter((a) => !removed.has(a.id));
}

export function parseRoute(hash) {
  const [name, value] = String(hash ?? "").replace(/^#\/?/, "").split("/");
  if (name === "bai" && value) return { view: "article", id: decodeURIComponentSafe(value) };
  if (name === "muc" && CATEGORIES.some(([id]) => id === value)) return { view: "feed", category: value };
  if (name === "da-luu") return { view: "saved" };
  return { view: "feed", category: "" };
}

function decodeURIComponentSafe(value) {
  try {
    return decodeURIComponent(value);
  } catch {
    return value;
  }
}

export const MAX_ZOOM = 5;

/**
 * Phóng to/kéo ảnh đã đặt vừa khung. Toạ độ tính từ tâm khung; điểm ảnh nằm dưới `point` đứng yên khi phóng.
 * Ảnh chỉ kéo được trong phần tràn ra ngoài khung, nên mép ảnh không bị hở.
 */
export function zoomImage(state, { factor = 1, point = { x: 0, y: 0 }, pan = { x: 0, y: 0 } }, viewport, image) {
  const scale = Math.min(MAX_ZOOM, Math.max(1, state.scale * factor));
  const ratio = scale / state.scale;
  const fit = image.width && image.height ? Math.min(viewport.width / image.width, viewport.height / image.height) : 0;
  const clamp = (value, size, frame) => {
    const max = Math.max(0, (size * scale - frame) / 2);
    return Math.min(max, Math.max(-max, value)) || 0;
  };
  return {
    scale,
    x: clamp(point.x - (point.x - state.x) * ratio + pan.x, fit ? image.width * fit : viewport.width, viewport.width),
    y: clamp(point.y - (point.y - state.y) * ratio + pan.y, fit ? image.height * fit : viewport.height, viewport.height),
  };
}
