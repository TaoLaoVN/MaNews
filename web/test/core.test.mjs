import assert from "node:assert/strict";
import { test } from "node:test";
import { decodeEntities, matchesQuery, mergeArticles, parseRoute, relativeTime, safeUrl, withoutRemoved, zoomImage, MAX_ZOOM } from "../public/app/core.js";

test("safeUrl chỉ nhận http(s) và giải mã &amp;", () => {
  assert.equal(safeUrl("https://a.vn/x.png?w=0&amp;s=1"), "https://a.vn/x.png?w=0&s=1");
  assert.equal(safeUrl("javascript:alert(1)"), null);
  assert.equal(safeUrl("javascript&#58;alert(1)"), null);
  assert.equal(safeUrl(null), null);
});

test("decodeEntities giữ nguyên mã lạ", () => {
  assert.equal(decodeEntities("A &quot;B&quot; &#x41; &foo; &#99999999;"), 'A "B" A &foo; &#99999999;');
});

test("tìm kiếm không phân biệt dấu", () => {
  const article = { title: "Đội tuyển bóng đá", source: "VnExpress", takeaways: ["Thắng 2-0"] };
  assert.ok(matchesQuery(article, "doi bong da"));
  assert.ok(matchesQuery(article, ""));
  assert.ok(!matchesQuery(article, "chứng khoán"));
});

test("gộp trang không trùng và gỡ bài bị xóa", () => {
  const merged = mergeArticles([{ id: "1" }], [{ id: "1" }, { id: "2" }]);
  assert.deepEqual(merged.map((a) => a.id), ["1", "2"]);
  assert.deepEqual(withoutRemoved(merged, ["1"]).map((a) => a.id), ["2"]);
});

test("định tuyến theo hash", () => {
  assert.deepEqual(parseRoute(""), { view: "feed", category: "" });
  assert.deepEqual(parseRoute("#/muc/kinh-te"), { view: "feed", category: "kinh-te" });
  assert.deepEqual(parseRoute("#/muc/la"), { view: "feed", category: "" });
  assert.deepEqual(parseRoute("#/bai/a_1"), { view: "article", id: "a_1" });
  assert.deepEqual(parseRoute("#/da-luu"), { view: "saved" });
});

test("thời gian tương đối", () => {
  const now = Date.parse("2026-12-03T10:00:00Z");
  assert.equal(relativeTime("2026-12-03T09:59:40Z", now), "Vừa xong");
  assert.equal(relativeTime("2026-12-03T07:00:00Z", now), "3 giờ trước");
  assert.equal(relativeTime("sai", now), "");
});

test("phóng to ảnh: giới hạn tỉ lệ, giữ điểm đang chạm, không kéo hở mép", () => {
  const viewport = { width: 1000, height: 2000 };
  const image = { width: 1200, height: 600 }; // đặt vừa khung thành 1000 x 500
  const start = { scale: 1, x: 0, y: 0 };
  const zoom = (state, gesture) => zoomImage(state, gesture, viewport, image);
  assert.equal(zoom(start, { factor: 100 }).scale, MAX_ZOOM);
  assert.equal(zoom(start, { factor: 0.2 }).scale, 1);
  assert.deepEqual(zoom(start, { pan: { x: 300, y: 300 } }), start);
  assert.equal(zoom(start, { factor: 2, point: { x: 250, y: 0 } }).x, -250);
  const dragged = zoom(zoom(start, { factor: 3 }), { pan: { x: 5000, y: 5000 } });
  assert.deepEqual(dragged, { scale: 3, x: 1000, y: 0 });
  assert.deepEqual(zoom(dragged, { factor: 0.1 }), start);
});
