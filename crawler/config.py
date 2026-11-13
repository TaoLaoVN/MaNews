import os

# API Endpoint configuration
WORKER_API_URL = os.getenv("WORKER_API_URL", "http://127.0.0.1:8787")
INGEST_KEY = os.getenv("INGEST_KEY", "dev-ingest-secret")

def _env_int(name: str, default: int) -> int:
    """Reads an int env var; unset/empty/invalid (e.g. an empty GitHub variable) falls back to default."""
    try:
        return int(os.getenv(name) or default)
    except ValueError:
        return default


def _env_float(name: str, default: float) -> float:
    try:
        return float(os.getenv(name) or default)
    except ValueError:
        return default


# Gemini translation (English -> Vietnamese). Limits change often and differ per model/project:
# set GEMINI_RPM / GEMINI_RPD to the values shown for your key in Google AI Studio.
# Defaults are deliberately conservative. Use a FREE-tier key (a billed key turns overruns into charges).
# GEMINI_API_KEY may contain several keys, one per line. Limits below apply to EACH key.
GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "")
# gemini-2.5-flash-lite is no longer served to new users (HTTP 404); Google points to gemini-3.5-flash-lite.
GEMINI_MODEL = os.getenv("GEMINI_MODEL") or "gemini-3.5-flash-lite"
GEMINI_RPM = _env_int("GEMINI_RPM", 5)                      # requests per minute allowed for the model
GEMINI_RPD = _env_int("GEMINI_RPD", 100)                    # requests per day allowed for the model
GEMINI_RPD_USAGE_RATIO = _env_float("GEMINI_RPD_USAGE_RATIO", 0.8)  # never plan to use more than this share of RPD
GEMINI_MAX_CALLS_PER_RUN = _env_int("GEMINI_MAX_CALLS_PER_RUN", 4)  # hard cap of requests per crawler run
GEMINI_BATCH_ARTICLES = _env_int("GEMINI_BATCH_ARTICLES", 3)        # articles translated per request
GEMINI_MAX_INPUT_CHARS = _env_int("GEMINI_MAX_INPUT_CHARS", 12000)  # input size cap per request
GEMINI_TIMEOUT = _env_int("GEMINI_TIMEOUT", 45)
GEMINI_MAX_ARTICLE_FAILURES = _env_int("GEMINI_MAX_ARTICLE_FAILURES", 3)  # skip an article after this many failed tries
# Muse (Meta Model API, OpenAI-compatible /chat/completions) runs IN PARALLEL with Gemini to cut translation time.
# It is a PAID, pay-as-you-go API: the two caps below bound the spend (MUSE_RPD requests per day, MUSE_MAX_CALLS_PER_RUN
# per crawler run). Unset MUSE_API_KEY = Gemini only. May hold several keys (comma/space/newline separated).
MUSE_API_KEY = os.getenv("MUSE_API_KEY", "")
MUSE_BASE_URL = os.getenv("MUSE_BASE_URL") or "https://api.meta.ai/v1"
MUSE_MODEL = os.getenv("MUSE_MODEL") or "muse-spark-1.3"
MUSE_RPM = _env_int("MUSE_RPM", 60)                          # self-imposed pacing (the account limit is far higher)
MUSE_RPD = _env_int("MUSE_RPD", 300)                         # hard daily cap of requests (spend guard)
MUSE_MAX_CALLS_PER_RUN = _env_int("MUSE_MAX_CALLS_PER_RUN", 20)
MUSE_TIMEOUT = _env_int("MUSE_TIMEOUT", 120)                 # reasoning models can take a while
MUSE_MAX_OUTPUT_TOKENS = _env_int("MUSE_MAX_OUTPUT_TOKENS", 8192)
# MuseWeb (UNOFFICIAL): drives the muse.ai consumer chat with a saved browser session (see muse_web.py).
# Off unless MUSE_WEB_STATE points to the storage_state file written by muse_login.py.
MUSE_WEB_STATE = os.getenv("MUSE_WEB_STATE", "")
MUSE_WEB_MAX_CALLS_PER_RUN = _env_int("MUSE_WEB_MAX_CALLS_PER_RUN", 20)  # chat messages per crawler run
MUSE_WEB_MAX_CHARS = _env_int("MUSE_WEB_MAX_CHARS", 4000)    # chat messages are said to be capped near 5000 chars
MUSE_WEB_TIMEOUT = _env_int("MUSE_WEB_TIMEOUT", 240)         # seconds to wait for one answer
MUSE_WEB_PIPELINE = _env_int("MUSE_WEB_PIPELINE", 6)             # chat messages sent back to back per call
MUSE_WEB_ARTICLES_PER_MESSAGE = _env_int("MUSE_WEB_ARTICLES_PER_MESSAGE", 3)
# Measured: with the saved session, a normal (headed) Chrome window delivers chat messages, while headless
# Chromium shows "Delivery not confirmed". So the default is headed; on a VPS run it under a virtual display
# (xvfb-run). MUSE_WEB_CHANNEL=chrome uses the installed Google Chrome; empty uses Playwright's Chromium.
MUSE_WEB_HEADLESS = (os.getenv("MUSE_WEB_HEADLESS") or "0") != "0"
MUSE_WEB_CHANNEL = os.getenv("MUSE_WEB_CHANNEL", "chrome")
TRANSLATE_MAX_ROUNDS = _env_int("TRANSLATE_MAX_ROUNDS", 5)   # pending-fetch rounds per run when Muse is on
CRAWLER_RUNS_PER_DAY = 24  # matches the cron schedule; used to split the daily budget if the ledger is unavailable

# Sources configuration
SOURCES = {
    "vnexpress": {
        "id": "vnexpress",
        "name": "VnExpress",
        "lang": "vi",
        "feeds": {
            "thoi-su": "https://vnexpress.net/rss/thoi-su.rss",
            "the-gioi": "https://vnexpress.net/rss/the-gioi.rss",
            "kinh-te": "https://vnexpress.net/rss/kinh-doanh.rss",
            "cong-nghe": "https://vnexpress.net/rss/khoa-hoc-cong-nghe.rss",
            "the-thao": "https://vnexpress.net/rss/the-thao.rss",
            "giai-tri": "https://vnexpress.net/rss/giai-tri.rss",
            "suc-khoe": "https://vnexpress.net/rss/suc-khoe.rss",
            "chuyen-la": "https://vnexpress.net/rss/chuyen-la.rss",
        }
    },
    "tuoitre": {
        "id": "tuoitre",
        "name": "Tuổi Trẻ",
        "lang": "vi",
        "feeds": {
            "thoi-su": "https://tuoitre.vn/rss/thoi-su.rss",
            "the-gioi": "https://tuoitre.vn/rss/the-gioi.rss",
            "kinh-te": "https://tuoitre.vn/rss/kinh-doanh.rss",
            "cong-nghe": "https://tuoitre.vn/rss/nhip-song-so.rss",
            "the-thao": "https://tuoitre.vn/rss/the-thao.rss",
            "giai-tri": "https://tuoitre.vn/rss/giai-tri.rss",
            "suc-khoe": "https://tuoitre.vn/rss/suc-khoe.rss",
        }
    },
    "dantri": {
        "id": "dantri",
        "name": "Dân Trí",
        "lang": "vi",
        "feeds": {
            "thoi-su": "https://dantri.com.vn/rss/thoi-su.rss",
            "the-gioi": "https://dantri.com.vn/rss/the-gioi.rss",
            "kinh-te": "https://dantri.com.vn/rss/kinh-doanh.rss",
            "cong-nghe": "https://dantri.com.vn/rss/cong-nghe.rss",
            "the-thao": "https://dantri.com.vn/rss/the-thao.rss",
            "giai-tri": "https://dantri.com.vn/rss/giai-tri.rss",
            "suc-khoe": "https://dantri.com.vn/rss/suc-khoe.rss",
        }
    },
    "vietnamnet": {
        "id": "vietnamnet",
        "name": "VietnamNet",
        "lang": "vi",
        "feeds": {
            "thoi-su": "https://vietnamnet.vn/rss/thoi-su.rss",
            "the-gioi": "https://vietnamnet.vn/rss/the-gioi.rss",
            "kinh-te": "https://vietnamnet.vn/rss/kinh-doanh.rss",
            "cong-nghe": "https://vietnamnet.vn/rss/cong-nghe.rss",
            "the-thao": "https://vietnamnet.vn/rss/the-thao.rss",
            "giai-tri": "https://vietnamnet.vn/rss/giai-tri.rss",
            "suc-khoe": "https://vietnamnet.vn/rss/suc-khoe.rss",
            "chuyen-la": "https://vietnamnet.vn/rss/chuyen-la.rss",
        }
    },
    "thanhnien": {
        "id": "thanhnien",
        "name": "Thanh Niên",
        "lang": "vi",
        "feeds": {
            "thoi-su": "https://thanhnien.vn/rss/thoi-su.rss",
            "the-gioi": "https://thanhnien.vn/rss/the-gioi.rss",
            "kinh-te": "https://thanhnien.vn/rss/kinh-te.rss",
            "cong-nghe": "https://thanhnien.vn/rss/cong-nghe.rss",
            "the-thao": "https://thanhnien.vn/rss/the-thao.rss",
            "giai-tri": "https://thanhnien.vn/rss/giai-tri.rss",
            "suc-khoe": "https://thanhnien.vn/rss/suc-khoe.rss",
            "chuyen-la": "https://thanhnien.vn/rss/the-gioi/chuyen-la.rss",
        }
    },
    "techcrunch": {
        "id": "techcrunch",
        "name": "TechCrunch",
        "lang": "en",
        "feeds": {
            "cong-nghe": "https://techcrunch.com/feed/",
        }
    },
    "bbc": {
        "id": "bbc",
        "name": "BBC News",
        "lang": "en",
        "feeds": {
            "the-gioi": "https://feeds.bbci.co.uk/news/world/rss.xml",
            "kinh-te": "https://feeds.bbci.co.uk/news/business/rss.xml",
            "cong-nghe": "https://feeds.bbci.co.uk/news/technology/rss.xml",
            "the-thao": "https://feeds.bbci.co.uk/sport/rss.xml",
            "suc-khoe": "https://feeds.bbci.co.uk/news/health/rss.xml",
        }
    },
    # Russian-language sources ("Nga" section). Handled like international news: ingested untranslated,
    # then upgraded to Vietnamese by the Gemini translation phase.
    "meduza": {
        "id": "meduza",
        "name": "Meduza",
        "lang": "ru",
        "feeds": {
            # Meduza only publishes one combined feed, so everything lands in "Thời sự".
            "thoi-su": "https://meduza.io/rss/all",
        }
    },
    "lenta": {
        "id": "lenta",
        "name": "Lenta.ru",
        "lang": "ru",
        "feeds": {
            "thoi-su": "https://lenta.ru/rss/news/russia",
            "the-gioi": "https://lenta.ru/rss/news/world",
            "kinh-te": "https://lenta.ru/rss/news/economics",
            "cong-nghe": "https://lenta.ru/rss/news/science",
            "the-thao": "https://lenta.ru/rss/news/sport",
            "giai-tri": "https://lenta.ru/rss/news/culture",
        }
    }
}

# Languages that are translated to Vietnamese (everything except Vietnamese itself).
FOREIGN_LANGS = {"en": "English", "ru": "Russian"}

# Crawler runtime settings
RETENTION_DAYS = _env_int("RETENTION_DAYS", 3)  # must match the Worker's RETENTION_DAYS (nightly purge)

# "Chuyện lạ" (odd news) is click-bait prone: titles containing these phrases are skipped for that category only.
# Matched case-insensitively against the title; extend the list as unsuitable stories show up.
CATEGORY_TITLE_BLOCKLIST = {
    "chuyen-la": [
        "tự tử", "tự sát", "tự vẫn", "hiếp dâm", "xâm hại", "dâm ô", "ấu dâm", "khiêu dâm", "18+",
        "ma túy", "thi thể", "xác chết", "tử vong", "giết người", "cưỡng bức",
    ],
}
BATCH_SIZE = 20
MAX_ARTICLES_PER_FEED = 10
REQUEST_TIMEOUT = 10
USER_AGENT = "MaNews/1.0 (+https://github.com/TaoLaoVN/MaNews)"
