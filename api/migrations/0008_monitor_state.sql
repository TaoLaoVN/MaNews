-- Migration 0008: state of the Telegram monitoring (src/monitor.ts), so an incident is announced once.
--   key   : 'ingest' (the whole pipeline) or 'source:<source id>'
--   value : 'open' while the problem lasts, 'closed' after the recovery message
--   updated_at : when the last alert or reminder for the incident was sent
-- Apply to the REMOTE D1 database BEFORE deploying the Worker that uses it:
--   npx wrangler d1 execute manews-db --remote --file=migrations/0008_monitor_state.sql
CREATE TABLE IF NOT EXISTS monitor_state (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL,
    updated_at TEXT NOT NULL DEFAULT (datetime('now'))
);
