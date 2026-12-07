-- Additive upgrade; preserves every existing row.
-- 1. "How I want it to look" photos on a project (project_photos stays "the space as it is now").
-- 2. Each contractor's workmanship score from Claude's review of their work photos (null until rated).
BEGIN;
CREATE TABLE IF NOT EXISTS project_inspiration_photos (
    project_id INTEGER NOT NULL REFERENCES project_requests(id) ON DELETE CASCADE,
    position INTEGER NOT NULL CHECK (position BETWEEN 0 AND 3),
    data_url TEXT NOT NULL,
    PRIMARY KEY (project_id, position)
);
ALTER TABLE users ADD COLUMN IF NOT EXISTS workmanship_score SMALLINT
    CHECK (workmanship_score BETWEEN 0 AND 100);
ALTER TABLE users ADD COLUMN IF NOT EXISTS workmanship_notes VARCHAR(500);
COMMIT;
