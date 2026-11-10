import sys
import time
from typing import List, Dict
from config import SOURCES, BATCH_SIZE, WORKER_API_URL, INGEST_KEY
from fetcher import fetch_feed_items, fetch_article_content
from summarizer import extract_takeaways_and_highlights
from ingest import push_articles_to_worker


def run_pipeline() -> int:
    print(f"[Pipeline] Starting crawler pipeline at {time.strftime('%Y-%m-%d %H:%M:%S')}")
    start_time = time.time()

    articles_to_ingest: List[Dict] = []
    seen_urls = set()

    for src_id, src_info in SOURCES.items():
        # In Phase 1, only process VN sources (VnExpress, TuoiTre)
        if src_info.get("lang") != "vi":
            continue

        print(f"[Pipeline] Scanning source: {src_info['name']}...")
        for cat_id, feed_url in src_info["feeds"].items():
            try:
                items = fetch_feed_items(feed_url, max_items=10)
                for item in items:
                    url = item["url"]
                    if url in seen_urls:
                        continue
                    seen_urls.add(url)

                    # Extract body
                    body = fetch_article_content(url)
                    if not body or len(body) < 100:
                        continue

                    # Summarize
                    takeaways, highlights = extract_takeaways_and_highlights(body)
                    if not takeaways:
                        continue

                    article_dto = {
                        "id": item["id"],
                        "url": url,
                        "source_id": src_id,
                        "category_id": cat_id,
                        "title": item["title"],
                        "title_original": None,
                        "thumbnail": item["thumbnail"],
                        "lang": "vi",
                        "published_at": item["published_at"],
                        "takeaways": takeaways,
                        "highlights": highlights
                    }
                    articles_to_ingest.append(article_dto)

                    # Early push if batch fills up
                    if len(articles_to_ingest) >= BATCH_SIZE:
                        push_articles_to_worker(articles_to_ingest)
                        articles_to_ingest = []

            except Exception as e:
                print(f"[Pipeline ERROR] Feed {feed_url} failed: {e}")

    # Push remaining
    if articles_to_ingest:
        push_articles_to_worker(articles_to_ingest)

    elapsed = time.time() - start_time
    print(f"[Pipeline] Completed in {elapsed:.2f} seconds.")
    return 0


if __name__ == "__main__":
    sys.exit(run_pipeline())
