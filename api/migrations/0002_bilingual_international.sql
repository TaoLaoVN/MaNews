-- Migration 0002: bilingual international news + Gemini quota ledger.
-- Apply to the REMOTE D1 database BEFORE deploying the matching Worker:
--   npx wrangler d1 execute manews-db --remote --file=migrations/0002_bilingual_international.sql
-- (Run it once only: ALTER TABLE ADD COLUMN is not idempotent.)

-- English originals of takeaways, set when `takeaways` holds a Gemini Vietnamese translation.
ALTER TABLE articles ADD COLUMN takeaways_original TEXT;

-- Per-day Gemini request counter (day = quota day in America/Los_Angeles, matching Google's reset).
CREATE TABLE IF NOT EXISTS gemini_usage (
    day TEXT PRIMARY KEY,
    calls INTEGER NOT NULL DEFAULT 0,
    exhausted INTEGER NOT NULL DEFAULT 0
);

-- New foreign-language sources (must exist before the crawler ingests their articles:
-- the ingest endpoint rejects a whole batch that contains an unknown source_id).
INSERT OR IGNORE INTO sources (id, name, url, rss_url, lang, is_active) VALUES
    ('bbc', 'BBC News', 'https://www.bbc.com/news', 'https://feeds.bbci.co.uk/news/world/rss.xml', 'en', 1),
    ('meduza', 'Meduza', 'https://meduza.io', 'https://meduza.io/rss/all', 'ru', 1),
    ('lenta', 'Lenta.ru', 'https://lenta.ru', 'https://lenta.ru/rss/news', 'ru', 1);
