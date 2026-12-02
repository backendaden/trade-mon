-- Run in the existing Trade-mon database using pgAdmin Query Tool.
BEGIN;
-- One daily window repeated on every consecutive calendar day, inclusive.
-- No existing quotes, jobs, availability, or status history are changed.
CREATE TABLE IF NOT EXISTS scheduled_jobs (
    quote_id INTEGER PRIMARY KEY REFERENCES quotes(id),
    contractor_id INTEGER NOT NULL REFERENCES users(id),
    customer_id INTEGER NOT NULL REFERENCES users(id),
    scheduled_date DATE NOT NULL CHECK (scheduled_date BETWEEN DATE '0001-01-01' AND DATE '9999-12-31'),
    duration_days INTEGER NOT NULL CHECK (duration_days BETWEEN 1 AND 365),
    end_date DATE GENERATED ALWAYS AS (scheduled_date + duration_days - 1) STORED,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    duration_minutes INTEGER GENERATED ALWAYS AS
        ((EXTRACT(EPOCH FROM (end_time - start_time)) / 60)::integer * duration_days) STORED,
    cancelled BOOLEAN NOT NULL DEFAULT false,
    version BIGINT NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (end_date <= DATE '9999-12-31'),
    CHECK (end_time > start_time AND end_time < TIME '24:00'),
    CHECK (EXTRACT(SECOND FROM start_time) = 0 AND EXTRACT(SECOND FROM end_time) = 0)
);
CREATE INDEX IF NOT EXISTS idx_scheduled_jobs_contractor_dates
    ON scheduled_jobs (contractor_id, scheduled_date, end_date);
CREATE INDEX IF NOT EXISTS idx_scheduled_jobs_customer ON scheduled_jobs (customer_id);
COMMIT;
