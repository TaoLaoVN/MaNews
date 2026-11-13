-- Migration 0006: category "Chuyện lạ" (odd news), fed from the papers' own "chuyen-la" sections.
-- Apply to the REMOTE D1 database BEFORE the crawler starts sending chuyen-la articles
-- (the Worker rejects a whole batch that contains an unknown category_id):
--   npx wrangler d1 execute manews-db --remote --file=migrations/0006_chuyen_la_category.sql
INSERT OR IGNORE INTO categories (id, name, order_index) VALUES ('chuyen-la', 'Chuyện lạ', 8);
