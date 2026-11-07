-- The kinds of work each contractor is good at, and a short bio.
-- Matching compares both with a project's description, so a roofer ranks
-- first on a roof job even within General Carpentry.
-- For a database that already exists. Run it as:
--   psql -U postgres -f database/add_contractor_skills.sql
-- A fresh database does not need this; database/schema.sql already includes it.

\c homeimprove

ALTER TABLE users ADD COLUMN IF NOT EXISTS skills VARCHAR(500);  -- comma separated, up to 10
ALTER TABLE users ADD COLUMN IF NOT EXISTS bio VARCHAR(500);

-- Demo data, same as schema.sql. Skipped for any demo account that was removed.
UPDATE users SET skills = 'Water heaters, Leak repair, Drains',
                 bio = 'Residential plumbing: leaking pipes, clogged drains and water heater swaps.'
    WHERE username = 'dave_plumbing' AND skills IS NULL;
UPDATE users SET skills = 'Sump pumps, Bathroom fixtures'
    WHERE username = 'bergen_pipes' AND skills IS NULL;
UPDATE users SET skills = 'Panel upgrades, Lighting, EV chargers'
    WHERE username = 'kellerelectric' AND skills IS NULL;
UPDATE users SET skills = 'Furnaces, Central air, Ductwork'
    WHERE username = 'vance_hvac' AND skills IS NULL;
UPDATE users SET skills = 'Trim and molding, Cabinets, Decks'
    WHERE username = 'oakwood_trim' AND skills IS NULL;

INSERT INTO users (username, password, role, full_name, trade, service_area, experience_years, skills, bio)
SELECT 'summit_roofing', 'testpass', 'contractor', 'Summit Roofing', 'General Carpentry', '16001', 5,
       'Roofing, Gutters, Siding',
       'Shingle roofs, flashing around chimneys and vents, and gutter work.'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE lower(username) = 'summit_roofing');
