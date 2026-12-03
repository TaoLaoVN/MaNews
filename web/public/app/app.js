import {
  CATEGORIES,
  categoryLabel,
  decodeEntities,
  matchesQuery,
  mergeArticles,
  parseRoute,
  relativeTime,
  safeUrl,
  withoutRemoved,
} from "./core.js";
import { createSpeaker, nextInList, speechSegments, SPEECH_RATES } from "./speech.js";
import { openViewer } from "./viewer.js";

const API = "https://manews-api.mahung09-12.workers.dev";
const PAGE_SIZE = 24;
const FRESH_MS = 5 * 60 * 1000; // bằng thời gian cache của API
const SIZES = ["vua", "lon", "rat-lon"];
const SIZE_LABELS = { vua: "Vừa", lon: "Lớn", "rat-lon": "Rất lớn" };

const store = {
  get(key, fallback) {
    try {
      return JSON.parse(localStorage.getItem(`manews.${key}`)) ?? fallback;
    } catch {
      return fallback;
    }
  },
  set(key, value) {
    try {
      localStorage.setItem(`manews.${key}`, JSON.stringify(value));
    } catch {
      // Hết dung lượng hoặc chế độ riêng tư chặn lưu: app vẫn chạy, chỉ không nhớ được.
    }
  },
};

const view = document.getElementById("view");
const search = document.getElementById("search");
const nav = document.getElementById("categories");
const toast = document.getElementById("toast");

let saved = store.get("saved", []);
let layout = store.get("layout", "grid");
let route = parseRoute(location.hash);
let renderToken = 0;
const feeds = new Map(); // category -> { articles, cursor, loadedAt, offline }
const scrollByHash = new Map();

/** Tạo phần tử; mọi nội dung từ API đều vào dạng văn bản, không bao giờ qua innerHTML. */
function el(tag, props = {}, ...children) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(props)) {
    if (value === undefined || value === null || value === false) continue;
    if (key.startsWith("on")) node.addEventListener(key.slice(2), value);
    else if (key === "class") node.className = value;
    else node.setAttribute(key, value === true ? "" : value);
  }
  node.append(...children.flat().filter((c) => c !== undefined && c !== null && c !== false && c !== ""));
  return node;
}

const text = (value) => decodeEntities(value);
const articleHref = (id) => `#/bai/${encodeURIComponent(id)}`;

async function api(path) {
  const response = await fetch(API + path, { signal: AbortSignal.timeout(15000) });
  if (!response.ok) throw Object.assign(new Error(`HTTP ${response.status}`), { status: response.status });
  return response.json();
}

function applyRemoved(ids) {
  if (!ids?.length) return;
  const kept = withoutRemoved(saved, ids);
  if (kept.length !== saved.length) {
    saved = kept;
    store.set("saved", saved);
  }
  for (const feed of feeds.values()) feed.articles = withoutRemoved(feed.articles, ids);
}

async function loadFeed(category, { more = false } = {}) {
  const current = feeds.get(category);
  const params = new URLSearchParams({ limit: String(PAGE_SIZE) });
  if (category) params.set("category", category);
  if (more && current?.cursor) params.set("cursor", current.cursor);
  try {
    const data = await api(`/feed?${params}`);
    applyRemoved(data.removed_ids);
    const articles = more ? mergeArticles(current.articles, data.articles) : data.articles;
    const feed = { articles, cursor: data.next_cursor, loadedAt: Date.now(), offline: false };
    feeds.set(category, feed);
    if (!more) store.set(`feed.${category || "all"}`, feed);
    return feed;
  } catch (error) {
    if (more) throw error;
    const cached = current ?? store.get(`feed.${category || "all"}`, null);
    if (!cached) throw error;
    const feed = { ...cached, offline: true };
    feeds.set(category, feed);
    return feed;
  }
}

function badges(article) {
  const list = [];
  if (article.impact === "high") list.push(el("span", { class: "badge badge-high" }, "⚡ Tác động cao"));
  if (article.sentiment === "positive") list.push(el("span", { class: "badge badge-up" }, "▲ Tích cực"));
  if (article.sentiment === "negative") list.push(el("span", { class: "badge badge-down" }, "▼ Tiêu cực"));
  return list;
}

function meta(article) {
  return el(
    "p",
    { class: "meta" },
    el("strong", {}, text(article.source ?? article.source_name)),
    el("span", {}, categoryLabel(article.category)),
    el("time", { datetime: article.published_at }, relativeTime(article.published_at)),
  );
}

function image(article, className, { zoomable = false } = {}) {
  const src = safeUrl(article.thumbnail);
  if (!src) return null;
  const frame = el("div", { class: className });
  const img = el("img", { src, alt: "", loading: "lazy", referrerpolicy: "no-referrer" });
  img.addEventListener("error", () => frame.remove());
  if (zoomable) {
    const open = () => openViewer(src);
    frame.append(el("button", { type: "button", class: "zoom", "aria-label": "Xem ảnh toàn màn hình", onclick: open }, img));
  } else {
    frame.append(img);
  }
  return frame;
}

function card(article) {
  const more = article.related_sources?.length ?? 0;
  return el(
    "li",
    {},
    el(
      "a",
      { class: "card", href: articleHref(article.id) },
      image(article, "card-image"),
      el(
        "div",
        { class: "card-body" },
        meta(article),
        el("h2", {}, text(article.title)),
        article.takeaways?.[0] && el("p", { class: "excerpt" }, text(article.takeaways[0])),
        el("div", { class: "badges" }, badges(article), more > 0 && el("span", { class: "badge" }, `+${more} báo cùng đưa`)),
      ),
    ),
  );
}

function notice(message, ...actions) {
  return el("div", { class: "notice", role: "status" }, el("p", {}, message), ...actions);
}

function skeleton() {
  return el(
    "div",
    { class: "cards grid", "aria-label": "Đang tải" },
    Array.from({ length: 6 }, () => el("div", { class: "card skeleton" })),
  );
}

function layoutSwitch() {
  const button = (value, label) =>
    el(
      "button",
      {
        type: "button",
        class: "chip",
        "aria-pressed": String(layout === value),
        onclick: () => {
          layout = value;
          store.set("layout", value);
          render();
        },
      },
      label,
    );
  return el("div", { class: "switch", role: "group", "aria-label": "Kiểu hiển thị" }, button("grid", "Lưới"), button("list", "Danh sách"));
}

function listing({ title, articles, emptyMessage, footer, banner }) {
  const query = search.value.trim();
  const shown = articles.filter((a) => matchesQuery(a, query));
  browsing = shown.map((a) => a.id);
  return [
    banner,
    el("div", { class: "heading" }, el("h1", {}, query ? `Tìm “${query}” trong ${title}` : title), layoutSwitch()),
    shown.length
      ? el("ul", { class: `cards ${layout}${query ? "" : " with-lead"}` }, shown.map(card))
      : notice(query ? "Không có bài nào khớp trong các tin đã tải." : emptyMessage),
    footer,
  ];
}

function paintFeed(category) {
  const feed = feeds.get(category);
  const title = category ? categoryLabel(category) : "Tin mới nhất";
  const banner =
    feed.offline &&
    notice("Không kết nối được máy chủ. Đang xem tin đã lưu trên trình duyệt.", retryButton(() => {
      feeds.delete(category);
      render();
    }));
  let footer = null;
  if (feed.cursor && !feed.offline) {
    const button = el("button", { type: "button", class: "button load-more" }, "Tải thêm tin");
    button.addEventListener("click", async () => {
      button.disabled = true;
      button.textContent = "Đang tải…";
      try {
        await loadFeed(category, { more: true });
        if (route.view === "feed" && route.category === category) paintFeed(category);
      } catch {
        button.disabled = false;
        button.textContent = "Lỗi mạng, bấm để thử lại";
      }
    });
    footer = button;
  }
  view.replaceChildren(...listing({ title, articles: feed.articles, emptyMessage: "Chưa có tin trong mục này.", footer, banner }).filter(Boolean));
}

function retryButton(action) {
  return el("button", { type: "button", class: "button", onclick: action }, "Thử lại");
}

async function showFeed(category, token) {
  const feed = feeds.get(category);
  if (!feed || feed.offline || Date.now() - feed.loadedAt > FRESH_MS) {
    view.replaceChildren(skeleton());
    try {
      await loadFeed(category);
    } catch {
      if (token === renderToken) view.replaceChildren(notice("Không tải được tin. Kiểm tra kết nối mạng.", retryButton(render)));
      return;
    }
  }
  if (token === renderToken) paintFeed(category);
}

function showSaved() {
  view.replaceChildren(
    ...listing({ title: "Bài đã lưu", articles: saved, emptyMessage: "Bạn chưa lưu bài nào. Mở một bài rồi bấm “Lưu bài”." }).filter(Boolean),
  );
}

/** Câu tiếng Việt, chạm để đối chiếu câu gốc khi bài là bản dịch. */
function bilingual(value, original) {
  if (!original || original === value) return el("span", {}, text(value));
  const source = el("span", { class: "original", hidden: true }, text(original));
  const button = el("button", { type: "button", class: "link", "aria-expanded": "false" }, "Câu gốc");
  button.addEventListener("click", () => {
    source.hidden = !source.hidden;
    button.setAttribute("aria-expanded", String(!source.hidden));
  });
  return el("span", {}, text(value), " ", button, source);
}

const HIGHLIGHT_LABELS = { metric: "Số liệu", quote: "Trích dẫn", lead: "Tiêu điểm", general: "Tiêu điểm" };

function relatedList(title, items) {
  if (!items.length) return null;
  return el(
    "section",
    { class: "related" },
    el("h2", {}, title),
    el(
      "ul",
      {},
      items.map((item) =>
        el(
          "li",
          {},
          el("a", { href: articleHref(item.id) }, image(item, "related-image"), el("div", {}, el("h3", {}, text(item.title)), meta(item))),
        ),
      ),
    ),
  );
}

function share(article, url) {
  const data = { title: text(article.title), url };
  if (navigator.share) {
    navigator.share(data).catch(() => {});
    return;
  }
  navigator.clipboard?.writeText(url).then(
    () => showToast("Đã chép liên kết bài gốc."),
    () => showToast("Trình duyệt không cho chép liên kết."),
  );
}

let toastTimer;
function showToast(message) {
  toast.textContent = message;
  toast.classList.add("show");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toast.classList.remove("show"), 2500);
}

// Nút Nghe của bài đang mở; bài được vẽ lại nhiều lần nên trạng thái nằm ở speaker, không ở nút.
let listenButton = null;
const speaker = createSpeaker({
  onChange: paintListenButton,
  onNotice: showToast,
  onFinished: (id) => {
    if (continuous) readNext(id);
  },
});
let continuous = store.get("continuous", false) === true;
let browsing = []; // id các bài của danh sách xem gần nhất: nghe liên tục đi dọc theo nó
let autoPlayId = null; // bài sẽ tự đọc khi mở xong
let nextButton = null;
let continuousButton = null;
let rateButton = null;
let speechRate = SPEECH_RATES.find(([id]) => id === store.get("speechRate", "thuong")) ?? SPEECH_RATES[1];
speaker?.setRate(speechRate[2]);

function paintListenButton() {
  if (!listenButton) return;
  const playing = speaker.activeId === listenButton.dataset.article;
  listenButton.textContent = playing ? "■ Dừng đọc" : "🔊 Nghe";
  listenButton.setAttribute("aria-pressed", String(playing));
  // Nút tốc độ chỉ hiện khi đang đọc
  rateButton.hidden = !playing;
  rateButton.textContent = speechRate[1];
  rateButton.setAttribute("aria-label", `Tốc độ đọc ${speechRate[1]}. Bấm để đổi`);
  nextButton.hidden = !playing || !nextInList(browsing, listenButton.dataset.article);
  continuousButton.setAttribute("aria-pressed", String(continuous));
}

function readNext(id) {
  const next = nextInList(browsing, id);
  if (!next || route.view !== "article" || route.id !== id) return;
  speaker.stop();
  autoPlayId = next;
  location.replace(articleHref(next)); // thay chỗ trong lịch sử: Quay lại vẫn về danh sách
}

function autoPlay(article) {
  if (!speaker || autoPlayId !== article.id) return;
  autoPlayId = null;
  speaker.play(article.id, speechSegments(article));
  // Không đọc được bài này (vd. thiếu giọng cho tiếng gốc): đi tiếp
  if (speaker.activeId !== article.id && continuous) readNext(article.id);
}

function toggleContinuous() {
  continuous = !continuous;
  store.set("continuous", continuous);
  paintListenButton();
}

function listenControl(article) {
  if (!speaker) return null;
  listenButton = el("button", { type: "button", class: "chip", "data-article": article.id });
  listenButton.addEventListener("click", () => {
    if (speaker.activeId === article.id) speaker.stop();
    else speaker.play(article.id, speechSegments(article));
  });
  rateButton = el("button", { type: "button", class: "chip", onclick: nextRate });
  nextButton = el("button", { type: "button", class: "chip", onclick: () => readNext(article.id) }, "⏭ Bài tiếp");
  continuousButton = el("button", { type: "button", class: "chip", onclick: toggleContinuous }, "Tự chuyển bài");
  paintListenButton();
  return [listenButton, nextButton, continuousButton, rateButton];
}

function nextRate() {
  speechRate = SPEECH_RATES[(SPEECH_RATES.indexOf(speechRate) + 1) % SPEECH_RATES.length];
  store.set("speechRate", speechRate[0]);
  speaker.setRate(speechRate[2]);
  paintListenButton();
}

function paintArticle(article, offline) {
  const url = safeUrl(article.url);
  const isSaved = saved.some((a) => a.id === article.id);
  const translated = article.lang !== "vi" && Boolean(article.title_original);
  const saveButton = el("button", { type: "button", class: "chip", "aria-pressed": String(isSaved) }, isSaved ? "★ Đã lưu" : "☆ Lưu bài");
  saveButton.addEventListener("click", () => {
    saved = saved.some((a) => a.id === article.id) ? saved.filter((a) => a.id !== article.id) : [article, ...saved];
    store.set("saved", saved);
    paintArticle(article, offline);
  });

  const sources = article.related_sources ?? [];
  const related = article.related_articles ?? [];
  document.title = `${text(article.title)} — MaNews`;

  view.replaceChildren(
    el(
      "div",
      { class: "detail" },
      el(
        "article",
        {},
        el(
          "div",
          { class: "toolbar" },
          el("a", { class: "chip", href: "#/", onclick: goBack }, "← Quay lại"),
          ...(listenControl(article) ?? []),
          saveButton,
          url && el("button", { type: "button", class: "chip", onclick: () => share(article, url) }, "Chia sẻ"),
        ),
        offline && notice("Đang xem bản đã lưu, chưa cập nhật được từ máy chủ."),
        meta(article),
        el("h1", {}, text(article.title)),
        article.title_original && el("p", { class: "title-original", lang: article.lang }, text(article.title_original)),
        el("div", { class: "badges" }, badges(article)),
        translated && el("p", { class: "hint" }, "Bản dịch tiếng Việt do AI thực hiện, có thể có sai sót. Hãy xem bài gốc để đối chiếu."),
        article.lang !== "vi" && !translated && el("p", { class: "hint" }, "Bài này chưa có bản dịch tiếng Việt."),
        image(article, "hero", { zoomable: true }),
        el(
          "section",
          { class: "summary" },
          el("h2", {}, "Tóm tắt 30 giây"),
          el("ul", {}, (article.takeaways ?? []).map((line, i) => el("li", {}, bilingual(line, article.takeaways_original?.[i])))),
        ),
        article.highlights?.length > 0 &&
          el(
            "section",
            {},
            el("h2", {}, "Điểm nhấn quan trọng"),
            article.highlights.map((h) =>
              el(
                "blockquote",
                { class: `highlight highlight-${HIGHLIGHT_LABELS[h.type] ? h.type : "general"}` },
                el("strong", {}, HIGHLIGHT_LABELS[h.type] ?? "Tiêu điểm"),
                el("p", {}, bilingual(h.text, h.text_original)),
              ),
            ),
          ),
        url &&
          el("a", { class: "button primary", href: url, target: "_blank", rel: "noopener noreferrer" }, `Đọc bài gốc tại ${text(article.source)} ↗`),
        sources.length > 0 &&
          el(
            "section",
            {},
            el("h2", {}, `Các báo khác cùng đưa tin (${sources.length})`),
            el(
              "ul",
              { class: "sources" },
              sources.map((s) => {
                const href = safeUrl(s.url);
                return href && el("li", {}, el("a", { href, target: "_blank", rel: "noopener noreferrer" }, el("strong", {}, text(s.source_name)), ` ${text(s.title)} ↗`));
              }),
            ),
          ),
      ),
      el(
        "aside",
        {},
        relatedList("Bài liên quan", related.filter((r) => r.match === "topic")),
        relatedList(`Cùng chuyên mục · ${categoryLabel(article.category)}`, related.filter((r) => r.match !== "topic")),
      ),
    ),
  );
}

let openedInApp = false;
function goBack(event) {
  if (!openedInApp) return; // mở thẳng từ liên kết: để href="#/" đưa về trang chủ
  event.preventDefault();
  history.back();
}

async function showArticle(id, token) {
  const local = saved.find((a) => a.id === id) ?? [...feeds.values()].flatMap((f) => f.articles).find((a) => a.id === id);
  if (local) paintArticle(local, false);
  else view.replaceChildren(skeleton());
  try {
    const article = await api(`/articles/${encodeURIComponent(id)}`);
    if (saved.some((a) => a.id === id)) {
      saved = saved.map((a) => (a.id === id ? article : a));
      store.set("saved", saved);
    }
    if (token !== renderToken) return;
    paintArticle(article, false);
    autoPlay(article);
  } catch (error) {
    if (error.status === 404) {
      applyRemoved([id]);
      if (speaker?.activeId === id) speaker.stop();
    }
    if (token !== renderToken) return;
    if (local && error.status !== 404) {
      paintArticle(local, true);
      autoPlay(local);
    } else if (autoPlayId === id && nextInList(browsing, id)) {
      // Bài kế tiếp không còn hoặc không tải được: bỏ qua
      const next = nextInList(browsing, id);
      browsing = browsing.filter((other) => other !== id);
      autoPlayId = next;
      location.replace(articleHref(next));
    } else
      view.replaceChildren(
        notice(
          error.status === 404 ? "Bài này không còn nữa (tin được giữ 3 ngày)." : "Không tải được bài viết. Kiểm tra kết nối mạng.",
          error.status === 404 ? el("a", { class: "button", href: "#/" }, "Về trang chủ") : retryButton(render),
        ),
      );
  }
}

function paintNav() {
  const link = (href, label, active) => el("a", { href, class: "tab", "aria-current": active ? "page" : null }, label);
  nav.replaceChildren(
    link("#/", "Tất cả", route.view === "feed" && !route.category),
    ...CATEGORIES.map(([id, label]) => link(`#/muc/${id}`, label, route.category === id)),
    link("#/da-luu", `★ Đã lưu${saved.length ? ` (${saved.length})` : ""}`, route.view === "saved"),
  );
  const active = nav.querySelector('[aria-current="page"]');
  if (active) nav.scrollLeft = active.offsetLeft - nav.offsetLeft - nav.clientWidth / 2 + active.offsetWidth / 2;
}

async function render() {
  const token = ++renderToken;
  route = parseRoute(location.hash);
  if (autoPlayId && !(route.view === "article" && route.id === autoPlayId)) autoPlayId = null;
  // Rời bài đang đọc thì ngừng đọc
  if (speaker?.activeId && !(route.view === "article" && route.id === speaker.activeId)) speaker.stop();
  document.title = "MaNews — Đọc tin trọng tâm trong 30 giây";
  document.body.dataset.view = route.view;
  paintNav();
  if (route.view === "article") await showArticle(route.id, token);
  else if (route.view === "saved") showSaved();
  else await showFeed(route.category, token);
  if (token === renderToken) paintNav();
}

window.addEventListener("pagehide", () => speaker?.stop());

window.addEventListener("hashchange", async (event) => {
  const from = new URL(event.oldURL).hash;
  scrollByHash.set(from, window.scrollY);
  openedInApp = true;
  const target = location.hash;
  const next = parseRoute(target);
  if (next.view === "article") window.scrollTo(0, 0);
  await render();
  if (next.view !== "article" && location.hash === target) window.scrollTo(0, scrollByHash.get(target) ?? 0);
});

search.addEventListener("input", () => {
  if (route.view === "article") location.hash = "#/";
  else if (route.view === "saved") showSaved();
  else if (feeds.has(route.category)) paintFeed(route.category);
});

const sizeButton = document.getElementById("text-size");
function applySize(size) {
  document.documentElement.dataset.size = size;
  sizeButton.title = `Cỡ chữ: ${SIZE_LABELS[size]}`;
  sizeButton.setAttribute("aria-label", `${sizeButton.title}. Bấm để đổi`);
}
applySize(SIZES.includes(store.get("size", "vua")) ? store.get("size", "vua") : "vua");
sizeButton.addEventListener("click", () => {
  const next = SIZES[(SIZES.indexOf(document.documentElement.dataset.size) + 1) % SIZES.length];
  applySize(next);
  store.set("size", next);
  showToast(`Cỡ chữ: ${SIZE_LABELS[next]}`);
});

document.getElementById("theme").addEventListener("click", () => {
  const root = document.documentElement;
  const dark = root.dataset.theme ? root.dataset.theme === "dark" : matchMedia("(prefers-color-scheme: dark)").matches;
  root.dataset.theme = dark ? "light" : "dark";
  store.set("theme", root.dataset.theme);
});

render();
