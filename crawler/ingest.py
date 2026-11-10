import requests
from typing import List, Dict, Optional, Set
from config import WORKER_API_URL, INGEST_KEY, BATCH_SIZE


def check_existing_urls(urls: List[str], api_url: str = WORKER_API_URL, key: str = INGEST_KEY) -> Set[str]:
    """
    Queries Worker API /internal/check-urls to find URLs that already exist in D1.
    Raises RuntimeError on failure to prevent blindly re-crawling all articles.
    """
    if not urls:
        return set()

    endpoint = f"{api_url.rstrip('/')}/internal/check-urls"
    headers = {
        "Content-Type": "application/json",
        "X-Ingest-Key": key
    }

    existing_set: Set[str] = set()
    chunk_size = 50
    for i in range(0, len(urls), chunk_size):
        chunk = urls[i:i + chunk_size]
        try:
            resp = requests.post(endpoint, json={"urls": chunk}, headers=headers, timeout=15)
            if resp.status_code == 200:
                data = resp.json()
                for u in data.get("existing_urls", []):
                    existing_set.add(u)
            else:
                raise RuntimeError(f"check_existing_urls API returned {resp.status_code}: {resp.text}")
        except Exception as e:
            raise RuntimeError(f"check_existing_urls network failure: {e}") from e

    return existing_set


def _headers(key: str) -> Dict[str, str]:
    return {"Content-Type": "application/json", "X-Ingest-Key": key}


def fetch_pending_translation(limit: int, api_url: str = WORKER_API_URL, key: str = INGEST_KEY) -> List[Dict]:
    """English articles in D1 that still have no Gemini translation (newest first). [] on any failure."""
    try:
        resp = requests.get(
            f"{api_url.rstrip('/')}/internal/pending-translation",
            params={"limit": limit}, headers=_headers(key), timeout=15,
        )
        if resp.status_code != 200:
            print(f"[Translate WARN] pending-translation returned {resp.status_code}")
            return []
        return resp.json().get("articles", [])
    except Exception as e:
        print(f"[Translate WARN] pending-translation failed: {e}")
        return []


def get_gemini_usage(day: str, api_url: str = WORKER_API_URL, key: str = INGEST_KEY,
                     key_id: Optional[str] = None) -> Optional[Dict]:
    """Persisted Gemini call count for a quota day (and API key id), or None when the ledger is unavailable."""
    try:
        params = {"day": day}
        if key_id:
            params["key_id"] = key_id
        resp = requests.get(
            f"{api_url.rstrip('/')}/internal/gemini-usage",
            params=params, headers=_headers(key), timeout=15,
        )
        if resp.status_code != 200:
            print(f"[Quota WARN] usage ledger returned {resp.status_code}")
            return None
        data = resp.json()
        return {"calls": int(data.get("calls", 0)), "exhausted": bool(data.get("exhausted", False))}
    except Exception as e:
        print(f"[Quota WARN] usage ledger unavailable: {e}")
        return None


def add_gemini_usage(day: str, add_calls: int = 0, exhausted: bool = False,
                     api_url: str = WORKER_API_URL, key: str = INGEST_KEY,
                     key_id: Optional[str] = None) -> bool:
    """Adds to the day's call counter and/or flags the day as exhausted. True only if the ledger accepted it."""
    try:
        payload = {"day": day, "add_calls": add_calls, "exhausted": exhausted}
        if key_id:
            payload["key_id"] = key_id
        resp = requests.post(
            f"{api_url.rstrip('/')}/internal/gemini-usage",
            json=payload,
            headers=_headers(key), timeout=15,
        )
        return resp.status_code == 200
    except Exception as e:
        print(f"[Quota WARN] could not write usage ledger: {e}")
        return False


def push_articles_to_worker(articles: List[Dict], api_url: str = WORKER_API_URL, key: str = INGEST_KEY) -> bool:
    """
    Batches articles (max 20 per request) and posts to Cloudflare Worker ingest endpoint.
    Returns True only if all batches succeed.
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
            resp = requests.post(endpoint, json=payload, headers=headers, timeout=20)
            if resp.status_code == 200:
                print(f"[Ingest] Successfully ingested chunk {i // BATCH_SIZE + 1} ({len(chunk)} articles)")
            else:
                print(f"[Ingest ERROR {resp.status_code}] Ingest failed: {resp.text}")
                success_all = False
        except Exception as e:
            print(f"[Ingest EXCEPTION] Network error: {e}")
            success_all = False

    return success_all
