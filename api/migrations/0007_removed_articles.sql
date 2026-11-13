-- Migration 0007: hide / delete a single article on demand (Telegram bot or POST /internal/moderate).
--
-- removed_articles does three jobs:
--   * action = 'hidden'  : the article stays in `articles` but every public query skips it (reversible).
--   * action = 'deleted' : the article row is gone; this row is the tombstone that makes the crawler's URL
--                          check report the URL as "already exists", so the same article is not ingested again.
--   * the Android app reads recent ids from /feed (removed_ids) and drops those articles from its local cache.
-- Rows older than 7 days are cleaned up by the nightly purge.
--
-- Apply to the REMOTE D1 database BEFORE deploying the Worker that uses it:
--   npx wrangler d1 execute manews-db --remote --file=migrations/0007_removed_articles.sql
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
