import time
import json
from config import SOURCES
from fetcher import fetch_feed_items, fetch_article_content
from summarizer import extract_takeaways_and_highlights


def run_test(target_count: int = 50):
    print(f"=== BẮT ĐẦU TEST {target_count} BÀI TỪ VNEXPRESS & TUỔI TRẺ ===")
    start_total_time = time.time()

    articles_to_process = []
    seen_urls = set()

    # Step 1: Collect RSS items across categories from both VN sources
    print("\n1. Đang quét RSS feeds...")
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

    # Step 2: Download, extract with trafilatura, and summarize
    print("\n2. Đang tải toàn văn bài viết và chạy TextRank (regex + âm tiết)...")
    processed_articles = []
    fetch_times = []
    nlp_times = []

    for idx, art in enumerate(articles_to_process, 1):
        t0 = time.time()
        body = fetch_article_content(art["url"])
        t1 = time.time()
        fetch_times.append(t1 - t0)

        if not body or len(body) < 100:
            print(f"[{idx}/{len(articles_to_process)}] [BỎ QUA] Không bóc được nội dung: {art['url']}")
            continue

        t_nlp_start = time.time()
        takeaways, highlights = extract_takeaways_and_highlights(body)
        t_nlp_end = time.time()
        nlp_times.append(t_nlp_end - t_nlp_start)

        art["takeaways"] = takeaways
        art["highlights"] = highlights
        art["body_len"] = len(body)
        processed_articles.append(art)
        print(f"[{idx}/{len(articles_to_process)}] [OK] {art['source_id'].upper()} - {art['title'][:50]}... ({len(takeaways)} takeaways, {len(highlights)} highlights)")

    total_time = time.time() - start_total_time
    avg_fetch = sum(fetch_times) / len(fetch_times) if fetch_times else 0
    avg_nlp = sum(nlp_times) / len(nlp_times) if nlp_times else 0

    print("\n" + "=" * 60)
    print("=== KẾT QUẢ ĐO ĐẠC HIỆU NĂNG ===")
    print(f"Tổng số bài bóc tách thành công: {len(processed_articles)}/{len(articles_to_process)}")
    print(f"Tổng thời gian toàn bộ tiến trình: {total_time:.2f} giây")
    print(f"Thời gian tải & bóc trafilatura TB: {avg_fetch:.3f} s/bài")
    print(f"Thời gian chạy NLP TextRank TB: {avg_nlp * 1000:.1f} ms/bài")
    print("=" * 60)

    # Step 3: Print detailed samples for quality inspection
    print("\n=== MẪU 3 BÀI VIẾT ĐỂ ĐÁNH GIÁ CHẤT LƯỢNG HIGHLIGHT & TAKEAWAYS ===")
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

    # Save summary report to JSON for inspection
    with open("test_results.json", "w", encoding="utf-8") as f:
        json.dump(processed_articles, f, ensure_ascii=False, indent=2)
    print("\n-> Toàn bộ dữ liệu kết quả test đã được lưu vào crawler/test_results.json")


if __name__ == "__main__":
    run_test(50)
