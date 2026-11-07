-- Run against the existing configured database; no demo data is inserted.
BEGIN;
CREATE TABLE IF NOT EXISTS material_estimates (
    id BIGSERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id),
    project_request_id INT NOT NULL REFERENCES project_requests(id),
    total_cost NUMERIC(14,2) NOT NULL CHECK (total_cost >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS material_estimate_items (
    estimate_id BIGINT NOT NULL REFERENCES material_estimates(id) ON DELETE CASCADE,
    item_index INT NOT NULL,
    name VARCHAR(100) NOT NULL CHECK (length(trim(name)) > 0),
    quantity NUMERIC(10,3) NOT NULL CHECK (quantity > 0 AND quantity <= 1000000),
    unit_cost NUMERIC(10,2) NOT NULL CHECK (unit_cost >= 0 AND unit_cost <= 1000000),
    description VARCHAR(1000),
    PRIMARY KEY (estimate_id, item_index)
);
CREATE INDEX IF NOT EXISTS idx_material_estimates_contractor ON material_estimates(contractor_id);
CREATE INDEX IF NOT EXISTS idx_material_estimates_project ON material_estimates(project_request_id);
COMMIT;
