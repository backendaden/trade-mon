-- Project requests, quote detail fields, and review text on ratings.
-- For a database that already has quotes and favorites. Run it as:
--   psql -U postgres -f database/add_projects_and_quote_details.sql
-- A fresh database does not need this; database/schema.sql already includes it.

\c homeimprove

CREATE TABLE IF NOT EXISTS project_requests (
    id SERIAL PRIMARY KEY,
    customer_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    trade VARCHAR(30) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    location VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'open',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_project_requests_customer ON project_requests (customer_id);
CREATE INDEX IF NOT EXISTS idx_project_requests_trade ON project_requests (trade, status);

-- A quote can now hang off a project request, and carries the start date and
-- labour hours the use case asks for, plus where it stands.
ALTER TABLE quotes ADD COLUMN IF NOT EXISTS project_request_id INT REFERENCES project_requests(id) ON DELETE CASCADE;
ALTER TABLE quotes ADD COLUMN IF NOT EXISTS hours INT;
ALTER TABLE quotes ADD COLUMN IF NOT EXISTS start_date DATE;
ALTER TABLE quotes ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'sent';

CREATE INDEX IF NOT EXISTS idx_quotes_project ON quotes (project_request_id);

-- Review text next to the stars.
ALTER TABLE ratings ADD COLUMN IF NOT EXISTS comment VARCHAR(1000);
