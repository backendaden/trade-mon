-- Contact details for every account, optional contractor credentials,
-- and photos of contractors' past work.
-- For a database that already exists. Run it as:
--   psql -U postgres -f database/add_profile_and_credentials.sql
-- A fresh database does not need this; database/schema.sql already includes it.
--
-- Existing rows keep NULL contact details; the app asks for them at signup only.
-- Existing plaintext passwords are upgraded to BCrypt hashes on each user's next login.

\c homeimprove

ALTER TABLE users ADD COLUMN IF NOT EXISTS full_name VARCHAR(100);
ALTER TABLE users ADD COLUMN IF NOT EXISTS email VARCHAR(254);
ALTER TABLE users ADD COLUMN IF NOT EXISTS phone VARCHAR(20);
ALTER TABLE users ADD COLUMN IF NOT EXISTS license_number VARCHAR(50);
ALTER TABLE users ADD COLUMN IF NOT EXISTS insurance_company VARCHAR(100);
ALTER TABLE users ADD COLUMN IF NOT EXISTS insurance_policy VARCHAR(50);
ALTER TABLE users ADD COLUMN IF NOT EXISTS business_registration VARCHAR(50);

-- One account per email, ignoring case. NULLs (older accounts) do not clash.
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email_lower ON users (lower(email));
-- Usernames were unique by exact match; login now ignores case, so enforce that too.
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_username_lower ON users (lower(username));

CREATE TABLE IF NOT EXISTS work_photos (
    id SERIAL PRIMARY KEY,
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    file_name VARCHAR(100) NOT NULL UNIQUE,
    content_type VARCHAR(20) NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_work_photos_contractor ON work_photos (contractor_id);
