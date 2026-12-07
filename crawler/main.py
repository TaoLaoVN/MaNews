import sys
import time
from typing import List, Dict
from config import (SOURCES, BATCH_SIZE, RETENTION_DAYS,
                    MAX_ARTICLES_PER_FEED, MAX_ARTICLES_PER_FOREIGN_FEED)
from fetcher import fetch_feed_items, fetch_article, is_within_retention
from summarizer import extract_takeaways_and_highlights, analyze_sentiment_and_impact
from ingest import (check_existing_urls, push_articles_to_worker, fetch_recent_articles,
                    fetch_crawl_settings)
from cluster import cluster_articles
from translator import run_translation_phase


def run_pipeline() -> int:
    print(f"[Pipeline] Starting crawler pipeline at {time.strftime('%Y-%m-%d %H:%M:%S')}")
    start_time = time.time()

    raw_feed_items: List[Dict] = []
    seen_urls_in_run = set()

    # Settings chosen on Telegram (/foreign, /source) win over the defaults in config.py.
    settings = fetch_crawl_settings()
    disabled = set(settings.get("disabled_sources") or [])
    foreign_quota = settings.get("foreign_per_feed")
    if not isinstance(foreign_quota, int):
        foreign_quota = MAX_ARTICLES_PER_FOREIGN_FEED

    # Step 1: Discover candidate articles from RSS feeds
    for src_id, src_info in SOURCES.items():
        src_lang = src_info.get("lang", "vi")
        max_items = MAX_ARTICLES_PER_FEED if src_lang == "vi" else foreign_quota
        if src_id in disabled or max_items <= 0:
            print(f"[Pipeline] {src_info['name']} is switched off; skipping.")
            continue

        print(f"[Pipeline] Scanning RSS feeds for {src_info['name']}...")
        source_count = 0
        for cat_id, feed_url in src_info["feeds"].items():
            try:
                items = fetch_feed_items(feed_url, max_items=max_items)
                print(f"  - [{src_info['name']}] {cat_id:<12}: {len(items)} items")
                source_count += len(items)
                for item in items:
                    url = item["url"]
                    if url not in seen_urls_in_run:
                        seen_urls_in_run.add(url)
                        item["source_id"] = src_id
                        item["category_id"] = cat_id
                        item["lang"] = src_lang
                        item["feed_only"] = bool(src_info.get("feed_only"))
                        raw_feed_items.append(item)
            except Exception as e:
                print(f"[Pipeline ERROR] Feed {feed_url} error: {e}")

        if source_count == 0:
            if src_lang == "vi":
                print(f"[Pipeline FATAL] Source {src_info['name']} returned ZERO articles across all feeds!")
                raise RuntimeError(f"Source {src_info['name']} returned ZERO articles across all feeds")
            # An international/Russian source being down must not block Vietnamese ingestion
            print(f"[Pipeline WARN] Source {src_info['name']} returned ZERO articles; skipping.")

    print(f"[Pipeline] Found {len(raw_feed_items)} total candidates across all feeds.")

    # Articles older than the retention window would be purged again tonight: do not ingest them.
    recent_items = [i for i in raw_feed_items if is_within_retention(i["published_at"], RETENTION_DAYS)]
    if len(recent_items) != len(raw_feed_items):
        print(f"[Pipeline] Skipping {len(raw_feed_items) - len(recent_items)} article(s) older than {RETENTION_DAYS} days.")
    raw_feed_items = recent_items

    # Step 2: Query D1 via Worker to filter out articles that already exist
    candidate_urls = [item["url"] for item in raw_feed_items]
    try:
        existing_urls = check_existing_urls(candidate_urls)
    except Exception as e:
        print(f"[Pipeline FATAL] check_existing_urls failed: {e}")
        return 1

    new_items = [item for item in raw_feed_items if item["url"] not in existing_urls]
    print(f"[Pipeline] {len(existing_urls)} articles already exist in D1. Processing {len(new_items)} new articles.")

    if not new_items:
        print("[Pipeline] No new articles to process. Exiting cleanly.")
        return 0

    # Step 3: Fetch full text and extract summary
    articles_to_ingest: List[Dict] = []
    overall_success = True

    for idx, item in enumerate(new_items, 1):
        url = item["url"]
        if item.get("feed_only"):
            # Source whose terms/robots.txt only allow its feed metadata (e.g. arXiv): never request the article page.
            body = item.get("feed_summary") or None
        else:
            body, og_image = fetch_article(url)
            if not item.get("thumbnail") and og_image:
                item["thumbnail"] = og_image
            time.sleep(0.5)  # Polite delay between requests

        if not body or len(body) < 150:
            # Register ignored article in D1 with empty takeaways so check-urls skips it next time
            articles_to_ingest.append({
                "id": item["id"],
                "url": url,
                "source_id": item["source_id"],
                "category_id": item["category_id"],
                "title": item["title"],
                "title_original": None,
                "thumbnail": item["thumbnail"],
                "lang": item["lang"],
                "published_at": item["published_at"],
                "takeaways": [],
                "highlights": []
            })
            continue

        takeaways, highlights = extract_takeaways_and_highlights(body, title=item["title"], lang=item["lang"])
        sentiment, impact = analyze_sentiment_and_impact(body, title=item["title"], takeaways=takeaways, lang=item["lang"])
        if not takeaways:
            articles_to_ingest.append({
                "id": item["id"],
                "url": url,
                "source_id": item["source_id"],
                "category_id": item["category_id"],
                "title": item["title"],
                "title_original": None,
                "thumbnail": item["thumbnail"],
                "lang": item["lang"],
                "published_at": item["published_at"],
                "takeaways": [],
                "highlights": []
            })
            continue

        article_dto = {
            "id": item["id"],
            "url": url,
            "source_id": item["source_id"],
            "category_id": item["category_id"],
            "title": item["title"],
            "title_original": None,
            "thumbnail": item["thumbnail"],
            "lang": item["lang"],
            "published_at": item["published_at"],
            "takeaways": takeaways,
            "highlights": highlights,
            "sentiment": sentiment,
            "impact": impact
        }
        articles_to_ingest.append(article_dto)

    # Step 4: Topic clustering & deduplication (12-hour window, Google News style grouping)
    print(f"[Pipeline] Clustering {len(articles_to_ingest)} articles within 12-hour window...")
    try:
        recent_articles = fetch_recent_articles(hours=12)
        clustered_articles = cluster_articles(articles_to_ingest, recent_articles, max_hours=12)
    except Exception as e:
        print(f"[Pipeline WARN] Clustering exception: {e}; falling back to standalone clusters")
        clustered_articles = articles_to_ingest
        for a in clustered_articles:
            if "cluster_id" not in a:
                a["cluster_id"] = a["id"]

    # Step 5: Push clustered articles to Worker
    if clustered_articles:
        ok = push_articles_to_worker(clustered_articles)
        if not ok:
            overall_success = False

    elapsed = time.time() - start_time
    print(f"[Pipeline] Finished in {elapsed:.2f} seconds.")

    if not overall_success:
        print("[Pipeline ERROR] Some or all article batches failed to ingest!")
        return 1

    return 0


if __name__ == "__main__":
    exit_code = run_pipeline()
    # Upgrade English articles to Gemini translations. Never let this fail the crawl.
    try:
        run_translation_phase()
    except Exception as e:
        print(f"[Translate WARN] translation phase aborted: {type(e).__name__}: {e}")
    sys.exit(exit_code)
