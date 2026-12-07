-- Migration 0012: turn off The Verge and Ars Technica (terms forbid scraping/translation, see docs/nguon-dieu-khoan.md)
-- and add arXiv (cs.AI) and Hugging Face blog.
-- Apply to the REMOTE D1 database BEFORE running the crawler with the matching config:
--   npx wrangler d1 execute manews-db --remote --file=migrations/0012_swap_foreign_tech_sources.sql
-- Safe to run more than once. Old articles from the two disabled sources are kept (is_active = 0 only).
UPDATE sources SET is_active = 0 WHERE id IN ('theverge', 'arstechnica');
INSERT OR IGNORE INTO sources (id, name, url, rss_url, lang, is_active) VALUES
    ('arxiv', 'arXiv (cs.AI)', 'https://arxiv.org', 'https://rss.arxiv.org/rss/cs.AI', 'en', 1),
    ('huggingface', 'Hugging Face', 'https://huggingface.co/blog', 'https://huggingface.co/blog/feed.xml', 'en', 1);
