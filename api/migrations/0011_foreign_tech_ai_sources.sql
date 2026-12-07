-- Migration 0011: English tech / AI sources (The Verge AI, Ars Technica AI), translated to Vietnamese.
-- Apply to the REMOTE D1 database BEFORE running the crawler with the matching config:
--   npx wrangler d1 execute manews-db --remote --file=migrations/0011_foreign_tech_ai_sources.sql
-- Safe to run more than once (INSERT OR IGNORE).
INSERT OR IGNORE INTO sources (id, name, url, rss_url, lang, is_active) VALUES
    ('theverge', 'The Verge', 'https://www.theverge.com', 'https://www.theverge.com/rss/ai-artificial-intelligence/index.xml', 'en', 1),
    ('arstechnica', 'Ars Technica', 'https://arstechnica.com', 'https://arstechnica.com/ai/feed/', 'en', 1);
