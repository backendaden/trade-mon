-- Quotes and favorite contractors.
-- For a database that already has the Milestone 1 tables. Run it as:
--   psql -U postgres -f database/add_quotes_and_favorites.sql
-- A fresh database does not need this; database/schema.sql already includes it.

\c homeimprove

CREATE TABLE IF NOT EXISTS quotes (
    id SERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    customer_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_title VARCHAR(100) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    price NUMERIC(10, 2) NOT NULL CHECK (price > 0),
    estimated_days INT NOT NULL CHECK (estimated_days BETWEEN 1 AND 365),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS favorites (
    id SERIAL PRIMARY KEY,
    customer_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (customer_id, contractor_id)
);

CREATE INDEX IF NOT EXISTS idx_quotes_customer ON quotes (customer_id);
CREATE INDEX IF NOT EXISTS idx_quotes_contractor ON quotes (contractor_id);
CREATE INDEX IF NOT EXISTS idx_favorites_customer ON favorites (customer_id);
