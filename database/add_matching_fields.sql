\c homeimprove

ALTER TABLE users ADD COLUMN trade VARCHAR(30);
ALTER TABLE users ADD COLUMN service_area VARCHAR(10);
ALTER TABLE users ADD COLUMN experience_years INT;

CREATE TABLE ratings (
    id SERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id),
    customer_id INT NOT NULL REFERENCES users(id),
    stars INT NOT NULL CHECK (stars BETWEEN 1 AND 5)
);