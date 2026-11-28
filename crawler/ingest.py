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


def fetch_recent_articles(hours: int = 12, api_url: str = WORKER_API_URL, key: str = INGEST_KEY) -> List[Dict]:
    """
    Fetches articles published in the last N hours from D1 for topic clustering & deduplication.
    """
    try:
        endpoint = f"{api_url.rstrip('/')}/internal/recent-articles"
        headers = _headers(key)
        resp = requests.get(endpoint, params={"hours": hours}, headers=headers, timeout=15)
        if resp.status_code == 200:
            return resp.json().get("articles", [])
        print(f"[Cluster WARN] recent-articles returned {resp.status_code}")
        return []
    except Exception as e:
        print(f"[Cluster WARN] could not fetch recent-articles: {e}")
        return []


def fetch_crawl_settings(api_url: str = WORKER_API_URL, key: str = INGEST_KEY) -> Dict:
    """Settings the admin chose on Telegram: {"foreign_per_feed": int|None, "disabled_sources": [id]}.
    Any failure (including an older Worker without the endpoint) returns {} so the crawl keeps its defaults."""
    try:
        resp = requests.get(f"{api_url.rstrip('/')}/internal/crawl-settings", headers=_headers(key), timeout=15)
        if resp.status_code != 200:
            print(f"[Settings WARN] crawl-settings returned {resp.status_code}; using defaults")
            return {}
        return resp.json()
    except Exception as e:
        print(f"[Settings WARN] could not read crawl-settings: {e}; using defaults")
        return {}


def _headers(key: str) -> Dict[str, str]:
    return {"Content-Type": "application/json", "X-Ingest-Key": key}


def fetch_pending_translation(limit: int, api_url: str = WORKER_API_URL, key: str = INGEST_KEY,
                              max_failures: int = 3) -> List[Dict]:
    """Foreign-language articles in D1 without a Gemini translation yet (newest first), skipping articles whose
    translation already failed `max_failures` times. [] on any failure."""
    try:
        resp = requests.get(
            f"{api_url.rstrip('/')}/internal/pending-translation",
            params={"limit": limit, "max_failures": max_failures}, headers=_headers(key), timeout=15,
        )
        if resp.status_code != 200:
            print(f"[Translate WARN] pending-translation returned {resp.status_code}")
            return []
        return resp.json().get("articles", [])
    except Exception as e:
        print(f"[Translate WARN] pending-translation failed: {e}")
        return []


def report_translation_failures(ids: List[str], api_url: str = WORKER_API_URL, key: str = INGEST_KEY) -> bool:
    """Counts one failed Gemini attempt for each article id (after enough failures an article is skipped)."""
    if not ids:
        return True
    try:
        resp = requests.post(
            f"{api_url.rstrip('/')}/internal/translation-failed",
            json={"ids": ids[:30]}, headers=_headers(key), timeout=15,
        )
        if resp.status_code != 200:
            print(f"[Translate WARN] translation-failed returned {resp.status_code} (failure tracking unavailable)")
        return resp.status_code == 200
    except Exception as e:
        print(f"[Translate WARN] could not report translation failures: {e}")
        return False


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
