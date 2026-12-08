-- Additive upgrade; preserves every existing row.
-- "How I want it to look" photos on a project (project_photos stays "the space as it is now").
BEGIN;
CREATE TABLE IF NOT EXISTS project_inspiration_photos (
    project_id INTEGER NOT NULL REFERENCES project_requests(id) ON DELETE CASCADE,
    position INTEGER NOT NULL CHECK (position BETWEEN 0 AND 3),
    data_url TEXT NOT NULL,
    PRIMARY KEY (project_id, position)
);
COMMIT;
