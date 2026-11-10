import os

# API Endpoint configuration
WORKER_API_URL = os.getenv("WORKER_API_URL", "http://127.0.0.1:8787")
INGEST_KEY = os.getenv("INGEST_KEY", "dev-ingest-secret")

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
    "techcrunch": {
        "id": "techcrunch",
        "name": "TechCrunch",
        "lang": "en",
        "feeds": {
            "cong-nghe": "https://techcrunch.com/feed/",
        }
    }
}

# Crawler runtime settings
BATCH_SIZE = 20
MAX_ARTICLES_PER_FEED = 10
REQUEST_TIMEOUT = 10
USER_AGENT = "MaNewsBot/1.0 (+https://github.com/TaoLaoVN/MaNews)"
