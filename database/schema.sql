-- Full schema for a brand new Trade-Mon database.
-- Run once on a fresh machine:  psql -U postgres -f database/schema.sql
-- The add_*.sql files are only for databases that already existed before those
-- features were added. Do NOT run this against a database you already have.

CREATE DATABASE homeimprove;

\c homeimprove

CREATE TABLE users (
    id SERIAL PRIMARY KEY,
    username VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    trade VARCHAR(30),
    service_area VARCHAR(10),
    experience_years INT
);

CREATE TABLE ratings (
    id SERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id),
    customer_id INT NOT NULL REFERENCES users(id),
    stars INT NOT NULL CHECK (stars BETWEEN 1 AND 5),
    comment VARCHAR(1000)
);

CREATE TABLE project_requests (
    id SERIAL PRIMARY KEY,
    customer_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    trade VARCHAR(30) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    location VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'open',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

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

CREATE TABLE favorites (
    id SERIAL PRIMARY KEY,
    customer_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (customer_id, contractor_id)
);

CREATE INDEX idx_project_requests_customer ON project_requests (customer_id);
CREATE INDEX idx_project_requests_trade ON project_requests (trade, status);
CREATE INDEX idx_quotes_customer ON quotes (customer_id);
CREATE INDEX idx_quotes_contractor ON quotes (contractor_id);
CREATE INDEX idx_quotes_project ON quotes (project_request_id);
CREATE INDEX idx_favorites_customer ON favorites (customer_id);

INSERT INTO users (username, password, role) VALUES ('testuser', 'testpass', 'customer');
