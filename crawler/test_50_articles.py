import time
import json
from config import SOURCES
from fetcher import fetch_feed_items, fetch_article_content
from summarizer import extract_takeaways_and_highlights


def run_test(target_count: int = 50):
    print(f"=== BẮT ĐẦU TEST {target_count} BÀI VỚI BỘ LỌC ĐÃ TỐI ƯU ===")
    start_total_time = time.time()

    articles_to_process = []
    seen_urls = set()

    vn_sources = ["vnexpress", "tuoitre"]
    for src_key in vn_sources:
        src_info = SOURCES[src_key]
        for cat_key, feed_url in src_info["feeds"].items():
            if len(articles_to_process) >= target_count:
                break
            try:
                items = fetch_feed_items(feed_url, max_items=5)
                for item in items:
                    if item["url"] not in seen_urls:
                        seen_urls.add(item["url"])
                        item["source_id"] = src_key
                        item["category_id"] = cat_key
                        articles_to_process.append(item)
                    if len(articles_to_process) >= target_count:
                        break
            except Exception as e:
                print(f"Lỗi khi đọc feed {feed_url}: {e}")

    print(f"-> Đã thu thập {len(articles_to_process)} URL từ RSS.")

    processed_articles = []
    fetch_times = []
    nlp_times = []

    metric_count = 0
    total_highlights_count = 0
    overlap_count = 0
    title_in_takeaways_count = 0

    for idx, art in enumerate(articles_to_process, 1):
        t0 = time.time()
        body = fetch_article_content(art["url"])
        t1 = time.time()
        fetch_times.append(t1 - t0)

        if not body or len(body) < 150:
            continue

        t_nlp_start = time.time()
        takeaways, highlights = extract_takeaways_and_highlights(body, title=art["title"])
        t_nlp_end = time.time()
        nlp_times.append(t_nlp_end - t_nlp_start)

        # Verification checks
        tw_set = set(t.strip().lower() for t in takeaways)
        hl_set = set(h["text"].strip().lower() for h in highlights)

        # Check overlap
        common = tw_set & hl_set
        if common:
            overlap_count += len(common)

        # Check title in takeaways
        norm_title = art["title"].strip().lower()
        for tw in takeaways:
            if tw.strip().lower() == norm_title or norm_title.startswith(tw.strip().lower()):
                title_in_takeaways_count += 1

        for h in highlights:
            total_highlights_count += 1
            if h["type"] == "metric":
                metric_count += 1

        art["takeaways"] = takeaways
        art["highlights"] = highlights
        processed_articles.append(art)
        print(f"[{idx}/{len(articles_to_process)}] [OK] {art['source_id'].upper()} - {art['title'][:45]}... ({len(takeaways)} takeaways, {len(highlights)} highlights)")

    total_time = time.time() - start_total_time
    avg_fetch = sum(fetch_times) / len(fetch_times) if fetch_times else 0
    avg_nlp = sum(nlp_times) / len(nlp_times) if nlp_times else 0

    print("\n" + "=" * 60)
    print("=== KẾT QUẢ KIỂM TRA CHẤT LƯỢNG MỚI ===")
    print(f"Tổng số bài xử lý thành công: {len(processed_articles)}/{len(articles_to_process)}")
    print(f"Tổng thời gian: {total_time:.2f} s (NLP TB: {avg_nlp * 1000:.1f} ms/bài)")
    print(f"Số lỗi tiêu đề lọt vào Takeaways: {title_in_takeaways_count} (Mục tiêu = 0)")
    print(f"Số câu lặp lại giữa Takeaways và Highlights: {overlap_count} (Mục tiêu = 0)")
    print(f"Tỷ lệ highlight metric: {metric_count}/{total_highlights_count} ({metric_count * 100 / max(1, total_highlights_count):.1f}%)")
    print("=" * 60)

    print("\n=== MẪU 3 BÀI VIẾT ĐỂ KIỂM TRA ===")
    for sample in processed_articles[:3]:
        print(f"\n📰 [{sample['source_id'].upper()}] {sample['title']}")
        print(f"🔗 Link: {sample['url']}")
        print("📌 TAKEAWAYS (Tóm tắt 30s):")
        for i, tw in enumerate(sample["takeaways"], 1):
            print(f"   {i}. {tw}")
        print("✨ HIGHLIGHTS:")
        for h in sample["highlights"]:
            badge = f"[{h['type'].upper()}]"
            print(f"   {badge:<10} {h['text']}")
        print("-" * 60)

    with open("test_results.json", "w", encoding="utf-8") as f:
        json.dump(processed_articles, f, ensure_ascii=False, indent=2)


if __name__ == "__main__":
    run_test(50)
