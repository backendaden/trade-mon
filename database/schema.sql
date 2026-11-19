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
    ('dave_plumbing',  4),
    ('bergen_pipes',   3),
    ('kellerelectric', 5)
) AS r(contractor_username, stars)
JOIN users c ON c.username = r.contractor_username
CROSS JOIN users cust
WHERE cust.username = 'testuser';
