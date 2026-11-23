-- Run only after reviewing existing data. Never removes or rewrites rows.
-- Locking closes the gap between checking duplicates and installing the indexes.
BEGIN;
SET LOCAL lock_timeout = '5s';
LOCK TABLE quotes IN SHARE ROW EXCLUSIVE MODE;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM quotes WHERE project_request_id IS NOT NULL
               GROUP BY project_request_id, contractor_id HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Duplicate contractor/project quotes exist. Review them; no data has been changed.';
    END IF;
    IF EXISTS (SELECT 1 FROM quotes WHERE project_request_id IS NOT NULL AND status = 'accepted'
               GROUP BY project_request_id HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Multiple accepted quotes exist for a project. Review them; no data has been changed.';
    END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_quotes_project_contractor
    ON quotes (project_request_id, contractor_id) WHERE project_request_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_quotes_project_accepted
    ON quotes (project_request_id) WHERE project_request_id IS NOT NULL AND status = 'accepted';
COMMIT;
