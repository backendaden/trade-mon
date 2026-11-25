CREATE DATABASE homeimprove;

\c homeimprove

-- ---------------------------------------------------------------------------
-- Accounts
-- ---------------------------------------------------------------------------

CREATE TABLE users (
    id SERIAL PRIMARY KEY,
    username VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,          -- BCrypt hash (older rows: plaintext until next login)
    role VARCHAR(20) NOT NULL,               -- 'customer' or 'contractor'
    full_name VARCHAR(100),
    email VARCHAR(254),
    phone VARCHAR(20),
    -- Contractor profile. NULL for customers.
    trade VARCHAR(30),
    service_area VARCHAR(10),
    experience_years INT,
    -- Optional contractor credentials, self-reported.
    license_number VARCHAR(50),
    insurance_company VARCHAR(100),
    insurance_policy VARCHAR(50),
    business_registration VARCHAR(50),
    -- Kinds of work the contractor is good at (comma separated, up to 10) and a
    -- short bio. Matching compares both with a project's description.
    skills VARCHAR(500),
    bio VARCHAR(500)
);

-- One account per email and per username, ignoring case.
CREATE UNIQUE INDEX idx_users_email_lower ON users (lower(email));
CREATE UNIQUE INDEX idx_users_username_lower ON users (lower(username));

-- Photos of a contractor's past work. The files live on disk under
-- app.uploads.dir; this table records which contractor owns each one.
CREATE TABLE work_photos (
    id SERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    file_name VARCHAR(100) NOT NULL UNIQUE,
    content_type VARCHAR(20) NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_work_photos_contractor ON work_photos (contractor_id);

-- ---------------------------------------------------------------------------
-- Ratings
-- ---------------------------------------------------------------------------

CREATE TABLE ratings (
    id SERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id),
    customer_id INT NOT NULL REFERENCES users(id),
    stars INT NOT NULL CHECK (stars BETWEEN 1 AND 5),
    comment VARCHAR(1000)
);

-- ---------------------------------------------------------------------------
-- Project requests, quotes, favorites
-- ---------------------------------------------------------------------------

CREATE TABLE project_requests (
    id SERIAL PRIMARY KEY,
    customer_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    trade VARCHAR(30) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    location VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'open',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_project_requests_customer ON project_requests (customer_id);
CREATE INDEX idx_project_requests_trade ON project_requests (trade, status);

-- A quote can answer a project request or be sent straight to a customer.
CREATE TABLE quotes (
    id SERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    customer_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    project_request_id INT REFERENCES project_requests(id) ON DELETE CASCADE,
    job_title VARCHAR(100) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    price NUMERIC(10, 2) NOT NULL CHECK (price > 0),
    estimated_days INT NOT NULL CHECK (estimated_days BETWEEN 1 AND 365),
    hours INT,
    start_date DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'sent',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_quotes_customer ON quotes (customer_id);
CREATE INDEX idx_quotes_contractor ON quotes (contractor_id);
CREATE INDEX idx_quotes_project ON quotes (project_request_id);

CREATE UNIQUE INDEX uq_quotes_project_contractor
    ON quotes (project_request_id, contractor_id) WHERE project_request_id IS NOT NULL;
CREATE UNIQUE INDEX uq_quotes_project_accepted
    ON quotes (project_request_id) WHERE project_request_id IS NOT NULL AND status = 'accepted';


CREATE TABLE IF NOT EXISTS job_status_updates (
    id BIGSERIAL PRIMARY KEY,
    quote_id INTEGER NOT NULL REFERENCES quotes(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL CHECK (status IN ('scheduled', 'in_progress', 'on_hold', 'completed')),
    note VARCHAR(300) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (status <> 'on_hold' OR length(trim(note)) > 0)
);
CREATE INDEX IF NOT EXISTS idx_job_status_latest ON job_status_updates (quote_id, id DESC);

CREATE TABLE favorites (
    id SERIAL PRIMARY KEY,
    customer_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (customer_id, contractor_id)
);

CREATE INDEX idx_favorites_customer ON favorites (customer_id);

-- ---------------------------------------------------------------------------
-- Contracts: the contractor signs first, then the customer
-- ---------------------------------------------------------------------------

CREATE TABLE contracts (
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
    -- DocuSeal signing (only when the backend has DOCUSEAL_API_KEY). Anyone holding a
    -- signing link can sign as that party, so the API never returns them in lists.
    docuseal_submission_id BIGINT,
    contractor_signing_url VARCHAR(500),
    customer_signing_url VARCHAR(500),
    contractor_signed_at TIMESTAMPTZ,
    customer_signed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_contracts_contractor ON contracts (contractor_id);
CREATE INDEX idx_contracts_customer ON contracts (customer_id);

-- ---------------------------------------------------------------------------
-- Material estimates
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS material_estimates (
    id BIGSERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id),
    project_request_id INT NOT NULL REFERENCES project_requests(id),
    total_cost NUMERIC(14,2) NOT NULL CHECK (total_cost >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS material_estimate_items (
    estimate_id BIGINT NOT NULL
        REFERENCES material_estimates(id) ON DELETE CASCADE,
    item_index INT NOT NULL,
    name VARCHAR(100) NOT NULL
        CHECK (length(trim(name)) > 0),
    quantity NUMERIC(10,3) NOT NULL
        CHECK (quantity > 0 AND quantity <= 1000000),
    unit_cost NUMERIC(10,2) NOT NULL
        CHECK (unit_cost >= 0 AND unit_cost <= 1000000),
    description VARCHAR(1000),
    PRIMARY KEY (estimate_id, item_index)
);

CREATE INDEX IF NOT EXISTS idx_material_estimates_contractor
    ON material_estimates(contractor_id);

CREATE INDEX IF NOT EXISTS idx_material_estimates_project
    ON material_estimates(project_request_id);

-- ---------------------------------------------------------------------------
-- Contractor availability
-- ---------------------------------------------------------------------------

CREATE TABLE contractor_availability (
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    day_of_week VARCHAR(3) NOT NULL
        CHECK (day_of_week IN ('mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun')),
    is_available BOOLEAN NOT NULL DEFAULT FALSE,
    start_time TIME,
    end_time TIME,
    PRIMARY KEY (contractor_id, day_of_week),
    CHECK (
        NOT is_available OR
        (start_time IS NOT NULL AND end_time IS NOT NULL
         AND end_time > start_time)
    )
);

-- ---------------------------------------------------------------------------
-- Contractor days off
-- ---------------------------------------------------------------------------

CREATE TABLE contractor_time_off (
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    off_date DATE NOT NULL,
    PRIMARY KEY (contractor_id, off_date)
);

-- Scheduled jobs
-- One daily window repeated on every consecutive calendar day, inclusive.
-- No existing quotes, jobs, availability, or status history are changed.
CREATE TABLE IF NOT EXISTS scheduled_jobs (
    quote_id INTEGER PRIMARY KEY REFERENCES quotes(id),
    contractor_id INTEGER NOT NULL REFERENCES users(id),
    customer_id INTEGER NOT NULL REFERENCES users(id),
    scheduled_date DATE NOT NULL CHECK (scheduled_date BETWEEN DATE '0001-01-01' AND DATE '9999-12-31'),
    duration_days INTEGER NOT NULL CHECK (duration_days BETWEEN 1 AND 365),
    end_date DATE GENERATED ALWAYS AS (scheduled_date + duration_days - 1) STORED,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    duration_minutes INTEGER GENERATED ALWAYS AS
        ((EXTRACT(EPOCH FROM (end_time - start_time)) / 60)::integer * duration_days) STORED,
    version BIGINT NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (end_date <= DATE '9999-12-31'),
    CHECK (end_time > start_time AND end_time < TIME '24:00'),
    CHECK (EXTRACT(SECOND FROM start_time) = 0 AND EXTRACT(SECOND FROM end_time) = 0)
);
CREATE INDEX IF NOT EXISTS idx_scheduled_jobs_contractor_dates
    ON scheduled_jobs (contractor_id, scheduled_date, end_date);
CREATE INDEX IF NOT EXISTS idx_scheduled_jobs_customer ON scheduled_jobs (customer_id);

-- V4 record integrity (same rules as the additive upgrade).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM ratings GROUP BY customer_id, contractor_id HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Duplicate rating pairs exist. Review them before upgrading; no rows have been changed.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'project_requests'::regclass AND conname = 'ck_project_requests_status') THEN
        ALTER TABLE project_requests ADD CONSTRAINT ck_project_requests_status CHECK (status IN ('open', 'awarded'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'quotes'::regclass AND conname = 'ck_quotes_status') THEN
        ALTER TABLE quotes ADD CONSTRAINT ck_quotes_status CHECK (status IN ('sent', 'accepted', 'declined'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'quotes'::regclass AND conname = 'ck_quotes_hours') THEN
        ALTER TABLE quotes ADD CONSTRAINT ck_quotes_hours CHECK (hours IS NULL OR hours BETWEEN 1 AND 2000);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'ratings'::regclass AND conname = 'uq_ratings_customer_contractor') THEN
        ALTER TABLE ratings ADD CONSTRAINT uq_ratings_customer_contractor UNIQUE (customer_id, contractor_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'ratings'::regclass AND conname = 'ck_ratings_distinct_parties') THEN
        ALTER TABLE ratings ADD CONSTRAINT ck_ratings_distinct_parties CHECK (customer_id <> contractor_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'project_requests'::regclass AND conname = 'uq_project_requests_id_customer') THEN
        ALTER TABLE project_requests ADD CONSTRAINT uq_project_requests_id_customer UNIQUE (id, customer_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'quotes'::regclass AND conname = 'uq_quotes_id_parties') THEN
        ALTER TABLE quotes ADD CONSTRAINT uq_quotes_id_parties UNIQUE (id, customer_id, contractor_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'quotes'::regclass AND conname = 'fk_quotes_project_customer') THEN
        ALTER TABLE quotes ADD CONSTRAINT fk_quotes_project_customer FOREIGN KEY (project_request_id, customer_id) REFERENCES project_requests(id, customer_id) ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'contracts'::regclass AND conname = 'fk_contracts_quote_parties') THEN
        ALTER TABLE contracts ADD CONSTRAINT fk_contracts_quote_parties FOREIGN KEY (quote_id, customer_id, contractor_id) REFERENCES quotes(id, customer_id, contractor_id) ON DELETE SET NULL (quote_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'scheduled_jobs'::regclass AND conname = 'fk_scheduled_jobs_quote_parties') THEN
        ALTER TABLE scheduled_jobs ADD CONSTRAINT fk_scheduled_jobs_quote_parties FOREIGN KEY (quote_id, customer_id, contractor_id) REFERENCES quotes(id, customer_id, contractor_id);
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_contracts_quote ON contracts(quote_id);

-- ---------------------------------------------------------------------------
-- Demo data. Remove before any real deployment: these accounts all use the
-- known password "testpass". It is stored as plaintext here and becomes a
-- BCrypt hash the first time each account logs in.
--
-- Trade values must match the TRADES list in the React pages exactly, because
-- MatchingService looks them up with an exact, case-sensitive query.
-- ---------------------------------------------------------------------------

INSERT INTO users (username, password, role, full_name) VALUES
    ('testuser', 'testpass', 'customer', 'Test Customer');

INSERT INTO users (username, password, role, full_name, trade, service_area, experience_years, skills, bio) VALUES
    ('dave_plumbing',  'testpass', 'contractor', 'Dave Plumbing',   'Plumbing',          '16057', 12,
        'Water heaters, Leak repair, Drains',
        'Residential plumbing: leaking pipes, clogged drains and water heater swaps.'),
    ('bergen_pipes',   'testpass', 'contractor', 'Bergen Pipes',    'Plumbing',          '16127',  4,
        'Sump pumps, Bathroom fixtures', NULL),
    ('kellerelectric', 'testpass', 'contractor', 'Keller Electric', 'Electrical',        '16057',  8,
        'Panel upgrades, Lighting, EV chargers', NULL),
    ('vance_hvac',     'testpass', 'contractor', 'Vance HVAC',      'HVAC',              '16066', 15,
        'Furnaces, Central air, Ductwork', NULL),
    ('oakwood_trim',   'testpass', 'contractor', 'Oakwood Trim',    'General Carpentry', '16001',  6,
        'Trim and molding, Cabinets, Decks', NULL),
    ('summit_roofing', 'testpass', 'contractor', 'Summit Roofing',  'General Carpentry', '16001',  5,
        'Roofing, Gutters, Siding',
        'Shingle roofs, flashing around chimneys and vents, and gutter work.');

INSERT INTO ratings (contractor_id, customer_id, stars)
SELECT c.id, cust.id, r.stars
FROM (VALUES
    ('dave_plumbing',  5),
    ('summit_roofing', 4),
    ('bergen_pipes',   3),
    ('kellerelectric', 5)
) AS r(contractor_username, stars)
JOIN users c ON c.username = r.contractor_username
CROSS JOIN users cust
WHERE cust.username = 'testuser';

-- Additive only: preserve every existing project and browser photo.
CREATE TABLE IF NOT EXISTS project_photos (
    project_id INTEGER NOT NULL REFERENCES project_requests(id) ON DELETE CASCADE,
    position INTEGER NOT NULL CHECK (position BETWEEN 0 AND 3),
    data_url TEXT NOT NULL,
    PRIMARY KEY (project_id, position)
);
