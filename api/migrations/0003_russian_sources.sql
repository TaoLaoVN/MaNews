-- Migration 0003: Russian-language sources ("Nga" section, lang = 'ru').
-- Apply to the REMOTE D1 database BEFORE running the crawler with the matching config:
--   npx wrangler d1 execute manews-db --remote --file=migrations/0003_russian_sources.sql
-- Safe to run more than once (INSERT OR IGNORE).
INSERT OR IGNORE INTO sources (id, name, url, rss_url, lang, is_active) VALUES
    ('meduza', 'Meduza', 'https://meduza.io', 'https://meduza.io/rss/all', 'ru', 1),
    ('lenta', 'Lenta.ru', 'https://lenta.ru', 'https://lenta.ru/rss/news', 'ru', 1);
