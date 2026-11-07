CREATE TABLE IF NOT EXISTS project_contracts (
    id BIGSERIAL PRIMARY KEY,
    contractor_id INTEGER NOT NULL REFERENCES users(id),
    customer_id INTEGER NOT NULL REFERENCES users(id),
    project_name TEXT NOT NULL,
    customer_name TEXT NOT NULL,
    contractor_name TEXT NOT NULL,
    description TEXT NOT NULL,
    cost NUMERIC(14,2) NOT NULL CHECK (cost > 0),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL CHECK (end_date >= start_date),
    terms TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'Unsigned',
    signature_name VARCHAR(100),
    signed_at TIMESTAMPTZ,
    CHECK ((status = 'Unsigned' AND signature_name IS NULL AND signed_at IS NULL)
        OR (status = 'Signed' AND signature_name IS NOT NULL AND signed_at IS NOT NULL))
);
