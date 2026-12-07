-- Additive upgrade; preserves every existing row.
-- Claude's rough materials list and cost range for a project (JSON, null until the owner asks for one).
ALTER TABLE project_requests ADD COLUMN IF NOT EXISTS ai_materials TEXT;
