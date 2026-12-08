-- Upgrade for the rough materials list on a project (JSON; NULL until the owner asks for one).
-- Keeps every existing row. Safe to run more than once, on a database that never had the column,
-- or on one where it was added earlier under the name ai_materials (that column is renamed, data kept).
-- Also removes the two unused workmanship columns from an earlier version; workmanship is now
-- worked out from reviews and work photos when matching runs, so nothing reads or writes them.
BEGIN;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'project_requests' AND column_name = 'ai_materials') THEN
        ALTER TABLE project_requests RENAME COLUMN ai_materials TO rough_materials;
    END IF;
END $$;
ALTER TABLE project_requests ADD COLUMN IF NOT EXISTS rough_materials TEXT;
ALTER TABLE users DROP COLUMN IF EXISTS workmanship_score;
ALTER TABLE users DROP COLUMN IF EXISTS workmanship_notes;
COMMIT;
