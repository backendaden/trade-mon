-- Additive upgrade; preserves all scheduled jobs and related records.
BEGIN;
ALTER TABLE scheduled_jobs ADD COLUMN IF NOT EXISTS cancelled BOOLEAN NOT NULL DEFAULT false;
COMMIT;
