import requests
from typing import List, Dict
from config import WORKER_API_URL, INGEST_KEY, BATCH_SIZE


def push_articles_to_worker(articles: List[Dict], api_url: str = WORKER_API_URL, key: str = INGEST_KEY) -> bool:
    """
    Batches articles (max 20 per request) and posts to Cloudflare Worker ingest endpoint.
    """
    if not articles:
        return True

    endpoint = f"{api_url.rstrip('/')}/internal/ingest"
    headers = {
        "Content-Type": "application/json",
        "X-Ingest-Key": key
    }

    success_all = True
    for i in range(0, len(articles), BATCH_SIZE):
        chunk = articles[i:i + BATCH_SIZE]
        payload = {"articles": chunk}
        try:
            resp = requests.post(endpoint, json=payload, headers=headers, timeout=15)
            if resp.status_code == 200:
                print(f"[Ingest] Successfully ingested chunk {i // BATCH_SIZE + 1} ({len(chunk)} articles)")
            else:
                print(f"[Ingest ERROR {resp.status_code}] Failed: {resp.text}")
                success_all = False
        except Exception as e:
            print(f"[Ingest EXCEPTION] {e}")
            success_all = False

    return success_all
