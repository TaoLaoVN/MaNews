// Xem ảnh toàn màn hình: chụm hai ngón hoặc lăn chuột để phóng to/thu nhỏ, kéo để di chuyển,
// chạm đúp để phóng nhanh; đóng bằng nút ✕, Esc hoặc Back.
import { zoomImage } from "./core.js";

const DOUBLE_TAP_SCALE = 2.5;
const DOUBLE_TAP_MS = 300;
const TAP_SLOP = 10;

export function openViewer(src) {
  const dialog = document.createElement("dialog");
  dialog.className = "viewer";
  dialog.setAttribute("aria-label", "Xem ảnh");
  const stage = document.createElement("div");
  stage.className = "viewer-stage";
  const img = document.createElement("img");
  img.referrerPolicy = "no-referrer";
  img.alt = "Ảnh bài viết";
  img.src = src;
  const close = document.createElement("button");
  close.type = "button";
  close.className = "viewer-close";
  close.setAttribute("aria-label", "Đóng ảnh");
  close.textContent = "✕";
  stage.append(img);
  dialog.append(stage, close);

  let state = { scale: 1, x: 0, y: 0 };
  function apply(gesture) {
    const image = { width: img.naturalWidth, height: img.naturalHeight };
    state = zoomImage(state, gesture, { width: stage.clientWidth, height: stage.clientHeight }, image);
    img.style.transform = `translate(${state.x}px, ${state.y}px) scale(${state.scale})`;
  }
  function fromCentre(x, y) {
    const box = stage.getBoundingClientRect();
    return { x: x - box.left - box.width / 2, y: y - box.top - box.height / 2 };
  }

  const pointers = new Map();
  let press = null; // một ngón chạm xuống và chưa xê dịch: có thể là một lần chạm
  let lastTap = null;
  function measure() {
    const list = [...pointers.values()];
    const x = list.reduce((sum, p) => sum + p.x, 0) / list.length;
    const y = list.reduce((sum, p) => sum + p.y, 0) / list.length;
    return { x, y, spread: list.length > 1 ? Math.hypot(list[0].x - list[1].x, list[0].y - list[1].y) : 0 };
  }

  stage.addEventListener("pointerdown", (event) => {
    if (event.button !== 0) return;
    stage.setPointerCapture(event.pointerId);
    pointers.set(event.pointerId, { x: event.clientX, y: event.clientY });
    press = pointers.size === 1 ? { x: event.clientX, y: event.clientY } : null;
  });
  stage.addEventListener("pointermove", (event) => {
    if (!pointers.has(event.pointerId)) return;
    const before = measure();
    pointers.set(event.pointerId, { x: event.clientX, y: event.clientY });
    const after = measure();
    if (press && Math.hypot(event.clientX - press.x, event.clientY - press.y) > TAP_SLOP) press = null;
    apply({
      factor: before.spread && after.spread ? after.spread / before.spread : 1,
      point: fromCentre(before.x, before.y),
      pan: { x: after.x - before.x, y: after.y - before.y },
    });
  });
  stage.addEventListener("pointerup", (event) => {
    pointers.delete(event.pointerId);
    if (!press) return;
    const now = event.timeStamp;
    if (lastTap && now - lastTap.time < DOUBLE_TAP_MS && Math.hypot(press.x - lastTap.x, press.y - lastTap.y) < 3 * TAP_SLOP) {
      apply({ factor: state.scale > 1 ? 1 / state.scale : DOUBLE_TAP_SCALE, point: fromCentre(press.x, press.y) });
      lastTap = null;
    } else {
      lastTap = { ...press, time: now };
    }
    press = null;
  });
  stage.addEventListener("pointercancel", (event) => {
    pointers.delete(event.pointerId);
    press = null;
  });
  stage.addEventListener(
    "wheel",
    (event) => {
      event.preventDefault();
      apply({ factor: Math.exp(-event.deltaY * 0.002), point: fromCentre(event.clientX, event.clientY) });
    },
    { passive: false },
  );
  img.addEventListener("error", () => {
    const message = document.createElement("p");
    message.className = "viewer-error";
    message.textContent = "Không tải được ảnh. Kiểm tra kết nối mạng.";
    img.replaceWith(message);
  });

  const onResize = () => apply({});
  const shut = () => dialog.close();
  window.addEventListener("resize", onResize);
  window.addEventListener("hashchange", shut);
  dialog.addEventListener("close", () => {
    window.removeEventListener("resize", onResize);
    window.removeEventListener("hashchange", shut);
    dialog.remove();
  });
  close.addEventListener("click", shut);

  document.body.append(dialog);
  dialog.showModal();
}
