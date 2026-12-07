-- Migration 0010: Vietnamese tech / AI sources (GenK AI feed, Znews technology).
-- Apply to the REMOTE D1 database BEFORE running the crawler with the matching config:
--   npx wrangler d1 execute manews-db --remote --file=migrations/0010_tech_ai_sources.sql
-- Safe to run more than once (INSERT OR IGNORE).
INSERT OR IGNORE INTO sources (id, name, url, rss_url, lang, is_active) VALUES
    ('genk', 'GenK', 'https://genk.vn', 'https://genk.vn/rss/ai.rss', 'vi', 1),
    ('znews', 'Znews', 'https://znews.vn', 'https://znews.vn/rss/cong-nghe.rss', 'vi', 1);
