-- Migration 0004: count failed Gemini translation attempts per article, so an article that keeps failing
-- validation is skipped after a few tries instead of using quota on every run.
-- Apply to the REMOTE D1 database (before or after deploying the Worker; the Worker tolerates the column
-- being absent):
--   npx wrangler d1 execute manews-db --remote --file=migrations/0004_translate_failures.sql
-- Run it once only: ALTER TABLE ADD COLUMN is not idempotent.
ALTER TABLE articles ADD COLUMN translate_failures INTEGER NOT NULL DEFAULT 0;
