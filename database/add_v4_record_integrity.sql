-- Requires the previously approved V4 migrations, including scheduled_jobs.
-- PostgreSQL 15+ supports preserving contract parties with SET NULL (quote_id).
-- Adds rules only. Existing invalid rows cause a rollback; none are deleted or rewritten.
BEGIN;
SET LOCAL lock_timeout = '5s';
LOCK TABLE project_requests, quotes, contracts, scheduled_jobs, ratings IN SHARE ROW EXCLUSIVE MODE;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM ratings GROUP BY customer_id, contractor_id HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Duplicate rating pairs exist. Review them before upgrading; no rows have been changed.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'project_requests'::regclass AND conname = 'ck_project_requests_status') THEN
        ALTER TABLE project_requests ADD CONSTRAINT ck_project_requests_status CHECK (status IN ('open', 'awarded'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'quotes'::regclass AND conname = 'ck_quotes_status') THEN
        ALTER TABLE quotes ADD CONSTRAINT ck_quotes_status CHECK (status IN ('sent', 'accepted', 'declined'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'quotes'::regclass AND conname = 'ck_quotes_hours') THEN
        ALTER TABLE quotes ADD CONSTRAINT ck_quotes_hours CHECK (hours IS NULL OR hours BETWEEN 1 AND 2000);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'ratings'::regclass AND conname = 'uq_ratings_customer_contractor') THEN
        ALTER TABLE ratings ADD CONSTRAINT uq_ratings_customer_contractor UNIQUE (customer_id, contractor_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'ratings'::regclass AND conname = 'ck_ratings_distinct_parties') THEN
        ALTER TABLE ratings ADD CONSTRAINT ck_ratings_distinct_parties CHECK (customer_id <> contractor_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'project_requests'::regclass AND conname = 'uq_project_requests_id_customer') THEN
        ALTER TABLE project_requests ADD CONSTRAINT uq_project_requests_id_customer UNIQUE (id, customer_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'quotes'::regclass AND conname = 'uq_quotes_id_parties') THEN
        ALTER TABLE quotes ADD CONSTRAINT uq_quotes_id_parties UNIQUE (id, customer_id, contractor_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'quotes'::regclass AND conname = 'fk_quotes_project_customer') THEN
        ALTER TABLE quotes ADD CONSTRAINT fk_quotes_project_customer FOREIGN KEY (project_request_id, customer_id) REFERENCES project_requests(id, customer_id) ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'contracts'::regclass AND conname = 'fk_contracts_quote_parties') THEN
        ALTER TABLE contracts ADD CONSTRAINT fk_contracts_quote_parties FOREIGN KEY (quote_id, customer_id, contractor_id) REFERENCES quotes(id, customer_id, contractor_id) ON DELETE SET NULL (quote_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'scheduled_jobs'::regclass AND conname = 'fk_scheduled_jobs_quote_parties') THEN
        ALTER TABLE scheduled_jobs ADD CONSTRAINT fk_scheduled_jobs_quote_parties FOREIGN KEY (quote_id, customer_id, contractor_id) REFERENCES quotes(id, customer_id, contractor_id);
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_contracts_quote ON contracts(quote_id);
COMMIT;
