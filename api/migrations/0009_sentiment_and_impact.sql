-- Migration 0009: Add sentiment and impact columns to articles table
ALTER TABLE articles ADD COLUMN sentiment TEXT CHECK (sentiment IN ('positive', 'negative', 'neutral'));
ALTER TABLE articles ADD COLUMN impact TEXT CHECK (impact IN ('high', 'medium', 'low'));

CREATE INDEX IF NOT EXISTS idx_articles_impact ON articles(impact);
