import re
import hashlib
from datetime import datetime, timezone
from typing import Dict, List, Optional
from urllib.parse import urlparse, urlunparse, parse_qsl, urlencode
import feedparser
import requests
import trafilatura
from dateutil import parser as date_parser
from config import USER_AGENT, REQUEST_TIMEOUT


def normalize_url(url: str) -> str:
    """
    Normalizes article URL by stripping tracking queries and fragments.
    """
    if not url:
        return ""
    parsed = urlparse(url.strip())
    ignored_params = {"utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "fbclid", "gclid"}
    query_items = [(k, v) for k, v in parse_qsl(parsed.query) if k.lower() not in ignored_params]
    new_query = urlencode(query_items)
    return urlunparse((parsed.scheme, parsed.netloc, parsed.path, parsed.params, new_query, ""))


def extract_thumbnail_from_entry(entry) -> Optional[str]:
    """Attempts to extract thumbnail URL from RSS feed entry."""
    if hasattr(entry, "media_content") and entry.media_content:
        for media in entry.media_content:
            if "image" in media.get("type", "") or media.get("medium") == "image":
                return media.get("url")

    if hasattr(entry, "enclosures") and entry.enclosures:
        for enc in entry.enclosures:
            if "image" in enc.get("type", ""):
                return enc.get("href")

    html_content = getattr(entry, "summary", "") or getattr(entry, "description", "")
    if html_content:
        match = re.search(r'<img[^>]+src=["\']([^"\']+)["\']', html_content, re.IGNORECASE)
        if match:
            return match.group(1)

    return None


def parse_published_at(entry) -> str:
    """Parses published date from RSS entry and converts to ISO 8601 UTC string."""
    date_str = getattr(entry, "published", None) or getattr(entry, "updated", None)
    if date_str:
        try:
            dt = date_parser.parse(date_str)
            if not dt.tzinfo:
                dt = dt.replace(tzinfo=timezone.utc)
            else:
                dt = dt.astimezone(timezone.utc)
            return dt.strftime("%Y-%m-%dT%H:%M:%SZ")
        except Exception:
            pass

    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def generate_article_id(url: str) -> str:
    """Generates a deterministic unique ID based on normalized URL."""
    norm = normalize_url(url)
    h = hashlib.sha256(norm.encode("utf-8")).hexdigest()[:12]
    return f"a_{h}"


def fetch_feed_items(feed_url: str, max_items: int = 15) -> List[Dict]:
    """
    Fetches and parses an RSS feed URL via requests for reliable network & headers handling.
    """
    headers = {
        "User-Agent": USER_AGENT,
        "Accept": "application/rss+xml, application/xml, text/xml, */*"
    }
    try:
        resp = requests.get(feed_url, headers=headers, timeout=REQUEST_TIMEOUT)
        if resp.status_code != 200:
            print(f"[Feed WARN] HTTP {resp.status_code} for {feed_url} | URL: {resp.url} | Body preview: {resp.text[:150]!r}")
            return []
        feed = feedparser.parse(resp.content)
    except Exception as e:
        print(f"[Feed EXCEPTION] Error fetching {feed_url}: {e}")
        return []

    items = []
    for entry in feed.entries[:max_items]:
        link = getattr(entry, "link", None)
        title = getattr(entry, "title", "").strip()
        if not link or not title:
            continue

        clean_url = normalize_url(link)
        thumbnail = extract_thumbnail_from_entry(entry)
        published_at = parse_published_at(entry)

        items.append({
            "id": generate_article_id(clean_url),
            "url": clean_url,
            "title": title,
            "thumbnail": thumbnail,
            "published_at": published_at,
        })

    return items


def fetch_article_content(url: str) -> Optional[str]:
    """Downloads webpage via requests and extracts clean article body using trafilatura."""
    headers = {
        "User-Agent": USER_AGENT,
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    }
    try:
        resp = requests.get(url, headers=headers, timeout=REQUEST_TIMEOUT)
        if resp.status_code != 200:
            return None
        text = trafilatura.extract(
            resp.text,
            include_comments=False,
            include_tables=False,
            no_fallback=False
        )
        return text.strip() if text else None
    except Exception:
        return None
