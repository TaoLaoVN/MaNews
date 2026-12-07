-- MaNews Schema Cloudflare D1 (SQLite)

CREATE TABLE IF NOT EXISTS sources (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    url TEXT NOT NULL,
    rss_url TEXT NOT NULL,
    lang TEXT NOT NULL DEFAULT 'vi',
    is_active INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS categories (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    order_index INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS articles (
    id TEXT PRIMARY KEY,
    url TEXT NOT NULL UNIQUE,
    source_id TEXT NOT NULL REFERENCES sources(id),
    category_id TEXT NOT NULL REFERENCES categories(id),
    title TEXT NOT NULL,
    title_original TEXT,
    thumbnail TEXT,
    lang TEXT NOT NULL DEFAULT 'vi',
    published_at TEXT NOT NULL,
    takeaways TEXT NOT NULL, -- JSON array: ["..."]
    takeaways_original TEXT, -- JSON array of English originals when takeaways is a Gemini translation
    translate_failures INTEGER NOT NULL DEFAULT 0, -- failed Gemini attempts; article skipped after a few
    cluster_id TEXT, -- identifier for topic grouping (Google News style)
    sentiment TEXT CHECK (sentiment IN ('positive', 'negative', 'neutral')),
    impact TEXT CHECK (impact IN ('high', 'medium', 'low')),
    created_at TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS highlights (
    id TEXT PRIMARY KEY,
    article_id TEXT NOT NULL REFERENCES articles(id) ON DELETE CASCADE,
    text TEXT NOT NULL,
    text_original TEXT,
    type TEXT NOT NULL, -- 'lead', 'quote', 'metric', 'general'
    order_index INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS gemini_usage (
    day TEXT PRIMARY KEY, -- quota day (America/Los_Angeles)
    calls INTEGER NOT NULL DEFAULT 0,
    exhausted INTEGER NOT NULL DEFAULT 0
);

-- Indexes for fast querying & feed cursor pagination
CREATE INDEX IF NOT EXISTS idx_articles_published ON articles(published_at DESC);
CREATE INDEX IF NOT EXISTS idx_articles_cat_published ON articles(category_id, published_at DESC);
CREATE INDEX IF NOT EXISTS idx_articles_source ON articles(source_id);
CREATE INDEX IF NOT EXISTS idx_articles_cluster ON articles(cluster_id);
CREATE INDEX IF NOT EXISTS idx_articles_impact ON articles(impact);
CREATE INDEX IF NOT EXISTS idx_highlights_article ON highlights(article_id, order_index ASC);
CREATE INDEX IF NOT EXISTS idx_sources_active ON sources(is_active);

-- Seed Categories
INSERT OR IGNORE INTO categories (id, name, order_index) VALUES
    ('thoi-su', 'Thời sự', 1),
    ('the-gioi', 'Thế giới', 2),
    ('kinh-te', 'Kinh tế', 3),
    ('cong-nghe', 'Công nghệ', 4),
    ('the-thao', 'Thể thao', 5),
    ('giai-tri', 'Giải trí', 6),
    ('suc-khoe', 'Sức khỏe', 7),
    ('chuyen-la', 'Chuyện lạ', 8);

-- Seed MVP Sources
INSERT OR IGNORE INTO sources (id, name, url, rss_url, lang, is_active) VALUES
    ('vnexpress', 'VnExpress', 'https://vnexpress.net', 'https://vnexpress.net/rss/tin-moi-nhat.rss', 'vi', 1),
    ('tuoitre', 'Tuổi Trẻ', 'https://tuoitre.vn', 'https://tuoitre.vn/rss/tin-moi-nhat.rss', 'vi', 1),
    ('dantri', 'Dân Trí', 'https://dantri.com.vn', 'https://dantri.com.vn/rss/thoi-su.rss', 'vi', 1),
    ('vietnamnet', 'VietnamNet', 'https://vietnamnet.vn', 'https://vietnamnet.vn/rss/thoi-su.rss', 'vi', 1),
    ('thanhnien', 'Thanh Niên', 'https://thanhnien.vn', 'https://thanhnien.vn/rss/thoi-su.rss', 'vi', 1),
    ('genk', 'GenK', 'https://genk.vn', 'https://genk.vn/rss/ai.rss', 'vi', 1),
    ('znews', 'Znews', 'https://znews.vn', 'https://znews.vn/rss/cong-nghe.rss', 'vi', 1),
    ('techcrunch', 'TechCrunch', 'https://techcrunch.com', 'https://techcrunch.com/feed/', 'en', 1),
    ('theverge', 'The Verge', 'https://www.theverge.com', 'https://www.theverge.com/rss/ai-artificial-intelligence/index.xml', 'en', 1),
    ('arstechnica', 'Ars Technica', 'https://arstechnica.com', 'https://arstechnica.com/ai/feed/', 'en', 1),
    ('bbc', 'BBC News', 'https://www.bbc.com/news', 'https://feeds.bbci.co.uk/news/world/rss.xml', 'en', 1),
    ('meduza', 'Meduza', 'https://meduza.io', 'https://meduza.io/rss/all', 'ru', 1),
    ('lenta', 'Lenta.ru', 'https://lenta.ru', 'https://lenta.ru/rss/news', 'ru', 1);

-- Hidden / permanently deleted articles (see migrations/0007_removed_articles.sql)
CREATE TABLE IF NOT EXISTS removed_articles (
    id TEXT PRIMARY KEY,
    url TEXT NOT NULL,
    title TEXT,
    source_id TEXT,
    action TEXT NOT NULL CHECK (action IN ('hidden', 'deleted')),
    created_at TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_removed_url ON removed_articles(url);
CREATE INDEX IF NOT EXISTS idx_removed_created ON removed_articles(created_at);

-- State of the Telegram monitoring (see migrations/0008_monitor_state.sql)
CREATE TABLE IF NOT EXISTS monitor_state (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL,
    updated_at TEXT NOT NULL DEFAULT (datetime('now'))
);
