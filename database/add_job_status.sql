BEGIN;
CREATE TABLE IF NOT EXISTS job_status_updates (
    id BIGSERIAL PRIMARY KEY,
    quote_id INTEGER NOT NULL REFERENCES quotes(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL CHECK (status IN ('scheduled', 'in_progress', 'on_hold', 'completed')),
    note VARCHAR(300) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (status <> 'on_hold' OR length(trim(note)) > 0)
);
CREATE INDEX IF NOT EXISTS idx_job_status_latest ON job_status_updates (quote_id, id DESC);
COMMIT;
