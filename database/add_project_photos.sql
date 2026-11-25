-- Additive only: preserve every existing project and browser photo.
CREATE TABLE IF NOT EXISTS project_photos (
    project_id INTEGER NOT NULL REFERENCES project_requests(id) ON DELETE CASCADE,
    position INTEGER NOT NULL CHECK (position BETWEEN 0 AND 3),
    data_url TEXT NOT NULL,
    PRIMARY KEY (project_id, position)
);
