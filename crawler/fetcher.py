import re
import time
import hashlib
import html
from datetime import datetime, timezone, timedelta
from typing import Dict, List, Optional
from urllib.parse import urlparse, urlunparse, parse_qsl, urlencode
import feedparser
import requests
import trafilatura
from dateutil import parser as date_parser
from config import USER_AGENT, REQUEST_TIMEOUT

# Vietnam Standard Time (UTC+7) for naive timestamps from Vietnamese news RSS (e.g. Tuổi Trẻ)
VN_TIMEZONE = timezone(timedelta(hours=7))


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

    # BBC and others publish <media:thumbnail>; some feeds (TechCrunch) give <media:content> with no type
    if getattr(entry, "media_thumbnail", None):
        for media in entry.media_thumbnail:
            if media.get("url"):
                return media["url"]
    if getattr(entry, "media_content", None):
        for media in entry.media_content:
            url = media.get("url") or ""
            if re.search(r"\.(jpe?g|png|webp|gif)(\?|$)", url, re.IGNORECASE):
                return url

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
                # Naive timestamps from Vietnamese feeds (e.g. Tuổi Trẻ) are in Vietnam time (UTC+7)
                dt = dt.replace(tzinfo=VN_TIMEZONE)
            dt_utc = dt.astimezone(timezone.utc)
            return dt_utc.strftime("%Y-%m-%dT%H:%M:%SZ")
        except Exception:
            pass

    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def is_within_retention(published_at: str, days: int, now: Optional[datetime] = None) -> bool:
    """False for an article older than the retention window: the Worker purges such articles every night, so
    re-ingesting one (it can still sit in an RSS feed) would just be deleted again. Unparsable dates are kept."""
    try:
        dt = datetime.strptime(published_at, "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=timezone.utc)
    except (TypeError, ValueError):
        return True
    return dt >= (now or datetime.now(timezone.utc)) - timedelta(days=days)


def generate_article_id(url: str) -> str:
    """Generates a deterministic unique ID based on normalized URL."""
    norm = normalize_url(url)
    h = hashlib.sha256(norm.encode("utf-8")).hexdigest()[:12]
    return f"a_{h}"


def unescape_html(text: str, max_passes: int = 3) -> str:
    """Decodes HTML entities until the text stops changing. Some feeds (VietnamNet) double-encode titles
    ("&amp;apos;" -> "&apos;" -> "'"), so a single html.unescape leaves visible entities behind."""
    text = text or ""
    for _ in range(max_passes):
        decoded = html.unescape(text)
        if decoded == text:
            break
        text = decoded
    return text.strip()


_ARXIV_PREFIX_RE = re.compile(r"^\s*arXiv:\S+\s+Announce Type:\s*\S+\s*Abstract:\s*", re.IGNORECASE)
_TAG_RE = re.compile(r"<[^>]+>")


def clean_feed_summary(raw: str) -> str:
    """Plain text of an RSS <description>, minus arXiv's "arXiv:ID Announce Type: new Abstract:" prefix."""
    text = unescape_html(_TAG_RE.sub(" ", raw or ""))
    text = _ARXIV_PREFIX_RE.sub("", text)
    return re.sub(r"\s+", " ", text).strip()


def fetch_feed_items(feed_url: str, max_items: int = 15, retries: int = 3) -> List[Dict]:
    """
    Fetches and parses an RSS feed URL via requests for reliable network & headers handling.
    Includes retries with backoff for transient CDN/network glitches.
    """
    headers = {
        "User-Agent": USER_AGENT,
        "Accept": "application/rss+xml, application/xml, text/xml, */*"
    }
    resp = None
    for attempt in range(1, retries + 1):
        try:
            resp = requests.get(feed_url, headers=headers, timeout=REQUEST_TIMEOUT)
            if resp.status_code == 200:
                break
            print(f"[Feed WARN] Attempt {attempt}/{retries}: HTTP {resp.status_code} for {feed_url}")
        except Exception as e:
            print(f"[Feed EXCEPTION] Attempt {attempt}/{retries}: Error fetching {feed_url}: {e}")
        if attempt < retries:
            time.sleep(1.5)

    if not resp or resp.status_code != 200:
        return []

    try:
        feed = feedparser.parse(resp.content)
    except Exception as e:
        print(f"[Feed EXCEPTION] Error parsing feed content for {feed_url}: {e}")
        return []

    items = []
    for entry in feed.entries[:max_items]:
        link = getattr(entry, "link", None)
        raw_title = getattr(entry, "title", "").strip()
        title = unescape_html(raw_title)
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
            "feed_summary": clean_feed_summary(getattr(entry, "summary", "")),
        })

    return items


_OG_META_RE = re.compile(r"<meta\b[^>]*>", re.IGNORECASE)
_OG_KEY_RE = re.compile(r"""(?:property|name)\s*=\s*["'](?:og:image|twitter:image)["']""", re.IGNORECASE)
_OG_CONTENT_RE = re.compile(r"""content\s*=\s*["']([^"']+)["']""", re.IGNORECASE)


def extract_og_image(html: bytes) -> Optional[str]:
    """Thumbnail fallback for feeds without images: the page's og:image / twitter:image."""
    head = html[:200000].decode("utf-8", errors="ignore")
    for tag in _OG_META_RE.findall(head):
        if _OG_KEY_RE.search(tag):
            m = _OG_CONTENT_RE.search(tag)
            if m and m.group(1).startswith("http"):
                return m.group(1).replace("&amp;", "&")
    return None


def fetch_article(url: str):
    """Downloads the page once; returns (clean body text or None, og:image or None)."""
    headers = {
        "User-Agent": USER_AGENT,
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    }
    try:
        resp = requests.get(url, headers=headers, timeout=REQUEST_TIMEOUT)
        if resp.status_code != 200:
            return None, None
        text = trafilatura.extract(
            resp.content,  # bytes: let trafilatura detect charset (resp.text mis-decodes UTF-8 pages without a header charset)
            include_comments=False,
            include_tables=False,
            no_fallback=False
        )
        return (text.strip() if text else None), extract_og_image(resp.content)
    except Exception:
        return None, None


def fetch_article_content(url: str) -> Optional[str]:
    """Downloads webpage via requests and extracts clean article body using trafilatura."""
    return fetch_article(url)[0]
