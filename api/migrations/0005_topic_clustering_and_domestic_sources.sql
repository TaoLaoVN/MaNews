-- Migration 0005: Topic clustering & additional domestic news sources (Dân Trí, VietnamNet, Thanh Niên).
-- Apply to the REMOTE D1 database:
--   npx wrangler d1 execute manews-db --remote --file=migrations/0005_topic_clustering_and_domestic_sources.sql

-- 1. Seed new domestic sources
INSERT OR IGNORE INTO sources (id, name, url, rss_url, lang, is_active) VALUES
    ('dantri', 'Dân Trí', 'https://dantri.com.vn', 'https://dantri.com.vn/rss/thoi-su.rss', 'vi', 1),
    ('vietnamnet', 'VietnamNet', 'https://vietnamnet.vn', 'https://vietnamnet.vn/rss/thoi-su.rss', 'vi', 1),
    ('thanhnien', 'Thanh Niên', 'https://thanhnien.vn', 'https://thanhnien.vn/rss/thoi-su.rss', 'vi', 1);

-- 2. Add cluster_id column to articles table
ALTER TABLE articles ADD COLUMN cluster_id TEXT;

-- 3. Create index for cluster lookups
CREATE INDEX IF NOT EXISTS idx_articles_cluster ON articles(cluster_id);
CREATE INDEX IF NOT EXISTS idx_articles_cat_cluster ON articles(category_id, cluster_id);

-- 4. Set cluster_id for existing articles to their own id
UPDATE articles SET cluster_id = id WHERE cluster_id IS NULL;
