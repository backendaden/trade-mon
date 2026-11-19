-- Contracts between a contractor and a customer, e-signed through DocuSeal when
-- the backend has DOCUSEAL_API_KEY set, otherwise signed by typed name.
-- Safe to run again on a database that already has the contracts table: it only adds missing columns.
-- For a database that already exists. Run it as:
--   psql -U postgres -f database/add_contracts.sql
-- A fresh database does not need this; database/schema.sql already includes it.

\c homeimprove

CREATE TABLE IF NOT EXISTS contracts (
    id SERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    customer_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    quote_id INT REFERENCES quotes(id) ON DELETE SET NULL,
    project_name VARCHAR(100) NOT NULL,
    contractor_name VARCHAR(100) NOT NULL,
    customer_name VARCHAR(100) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    cost NUMERIC(10, 2) NOT NULL CHECK (cost > 0),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL CHECK (end_date >= start_date),
    terms VARCHAR(4000) NOT NULL,              -- one term per line
    status VARCHAR(30) NOT NULL DEFAULT 'awaiting_contractor'
        CHECK (status IN ('awaiting_contractor', 'awaiting_customer', 'signed', 'declined')),
    contractor_signature VARCHAR(100),
    customer_signature VARCHAR(100),
    docuseal_submission_id BIGINT,
    -- Signing links. Anyone holding one can sign as that party, so the API never returns them in lists.
    contractor_signing_url VARCHAR(500),
    customer_signing_url VARCHAR(500),
    contractor_signed_at TIMESTAMPTZ,
    customer_signed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE contracts
    ADD COLUMN IF NOT EXISTS contractor_signature VARCHAR(100),
    ADD COLUMN IF NOT EXISTS customer_signature VARCHAR(100),
    ADD COLUMN IF NOT EXISTS docuseal_submission_id BIGINT,
    ADD COLUMN IF NOT EXISTS contractor_signing_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS customer_signing_url VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_contracts_contractor ON contracts (contractor_id);
CREATE INDEX IF NOT EXISTS idx_contracts_customer ON contracts (customer_id);
