-- ===========================================================================
-- TRADE-MON example data
--
-- Loaded automatically at the end of schema.sql. It can also be loaded on its
-- own into an EMPTY homeimprove database:
--
--     psql -U postgres -d homeimprove -f database/sample_data.sql
--
-- Every account uses the password "testpass". It is stored as plaintext here
-- and becomes a BCrypt hash the first time each account logs in.
--
-- Dates are relative to the day the script runs (CURRENT_DATE), so the
-- availability, schedule and job-status examples always look current.
--
-- What is here, and what each piece demonstrates:
--   4 customers, 10 contractors (at least two in each of the five trades)
--   weekly hours and days off      -> availability filter and score in matching
--   bergen_pipes fully scheduled      -> a contractor removed as "no free day"
--   floorcraft with no hours set   -> "Mon-Fri assumed" in matching
--   8 project requests             -> open, awarded, with and without quotes
--   13 quotes                      -> sent, accepted and declined
--   job status history             -> scheduled, in progress, on hold, completed
--   ratings ONLY on completed jobs -> the "rate after completion" rule
--   contracts                      -> signed, and awaiting the customer
--   material estimates, favorites
-- ===========================================================================

-- ---------------------------------------------------------------------------
-- Accounts
-- Trade values must match the TRADES list in the React pages exactly, because
-- MatchingService looks them up with an exact, case-sensitive query.
-- ---------------------------------------------------------------------------

INSERT INTO users (username, password, role, full_name, email, phone) VALUES
    ('testuser',  'testpass', 'customer', 'Test Customer',  'testuser@example.com',  '724-555-0100'),
    ('maria_g',   'testpass', 'customer', 'Maria Garcia',   'maria.g@example.com',   '724-555-0101'),
    ('james_k',   'testpass', 'customer', 'James Kowalski', 'james.k@example.com',   '724-555-0102'),
    ('priya_s',   'testpass', 'customer', 'Priya Shah',     'priya.s@example.com',   '724-555-0103');

INSERT INTO users (username, password, role, full_name, email, phone, trade, service_area, experience_years,
                   license_number, insurance_company, insurance_policy, business_registration, skills, bio) VALUES
    ('dave_plumbing',  'testpass', 'contractor', 'Dave Plumbing',   'dave@example.com',   '724-555-0200',
        'Plumbing', '16057', 12, 'PA-PL-104882', 'Keystone Mutual', 'KM-55231', 'PA-BR-7731',
        'Water heaters, Leak repair, Drains',
        'Residential plumbing: leaking pipes, clogged drains and water heater swaps.'),
    ('bergen_pipes',   'testpass', 'contractor', 'Bergen Pipes',    'bergen@example.com', '724-555-0201',
        'Plumbing', '16127',  4, NULL, NULL, NULL, NULL,
        'Sump pumps, Bathroom fixtures', NULL),
    ('kellerelectric', 'testpass', 'contractor', 'Keller Electric', 'keller@example.com', '724-555-0202',
        'Electrical', '16057',  8, 'PA-EL-220931', 'Allegheny Casualty', 'AC-90412', NULL,
        'Panel upgrades, Lighting, EV chargers', NULL),
    ('brightwire',     'testpass', 'contractor', 'Brightwire Electric', 'brightwire@example.com', '724-555-0203',
        'Electrical', '16066', 14, 'PA-EL-118402', NULL, NULL, 'PA-BR-6610',
        'Rewiring, Generators, Outlets, Ceiling fans',
        'Whole-house rewiring for older homes, standby generators and new circuits.'),
    ('vance_hvac',     'testpass', 'contractor', 'Vance HVAC',      'vance@example.com',  '724-555-0204',
        'HVAC', '16066', 15, NULL, 'Keystone Mutual', 'KM-71820', NULL,
        'Furnaces, Central air, Ductwork', NULL),
    ('coolbreeze_hvac','testpass', 'contractor', 'Cool Breeze HVAC','coolbreeze@example.com', '724-555-0205',
        'HVAC', '16001',  7, NULL, NULL, NULL, NULL,
        'Heat pumps, Mini splits, Thermostats',
        'Ductless mini splits and heat pump installs, plus smart thermostat setup.'),
    ('oakwood_trim',   'testpass', 'contractor', 'Oakwood Trim',    'oakwood@example.com','724-555-0206',
        'General Carpentry', '16001',  6, NULL, NULL, NULL, NULL,
        'Trim and molding, Cabinets, Decks', NULL),
    ('summit_roofing', 'testpass', 'contractor', 'Summit Roofing',  'summit@example.com', '724-555-0207',
        'General Carpentry', '16001',  5, NULL, 'Allegheny Casualty', 'AC-11873', NULL,
        'Roofing, Gutters, Siding',
        'Shingle roofs, flashing around chimneys and vents, and gutter work.'),
    ('tile_masters',   'testpass', 'contractor', 'Tile Masters',    'tilemasters@example.com', '724-555-0208',
        'Tiling/Flooring', '16001',  9, NULL, NULL, NULL, 'PA-BR-5521',
        'Bathroom tile, Backsplashes, Hardwood floors',
        'Tile showers, kitchen backsplashes and hardwood refinishing.'),
    ('floorcraft',     'testpass', 'contractor', 'Floorcraft',      'floorcraft@example.com', '724-555-0209',
        'Tiling/Flooring', '16057',  3, NULL, NULL, NULL, NULL,
        'Laminate, Vinyl plank, Carpet', NULL);

-- ---------------------------------------------------------------------------
-- Weekly working hours. floorcraft has none, so matching assumes Mon-Fri.
-- ---------------------------------------------------------------------------

INSERT INTO contractor_availability (contractor_id, day_of_week, is_available, start_time, end_time)
SELECT u.id, d.day, d.available, d.start_time, d.end_time
FROM users u
JOIN (VALUES
    -- Weekday crews
    ('dave_plumbing',  'mon', TRUE, TIME '07:00', TIME '16:00'), ('dave_plumbing',  'tue', TRUE, TIME '07:00', TIME '16:00'),
    ('dave_plumbing',  'wed', TRUE, TIME '07:00', TIME '16:00'), ('dave_plumbing',  'thu', TRUE, TIME '07:00', TIME '16:00'),
    ('dave_plumbing',  'fri', TRUE, TIME '07:00', TIME '16:00'), ('dave_plumbing',  'sat', FALSE, NULL, NULL),
    ('bergen_pipes',   'mon', TRUE, TIME '08:00', TIME '17:00'), ('bergen_pipes',   'tue', TRUE, TIME '08:00', TIME '17:00'),
    ('bergen_pipes',   'wed', TRUE, TIME '08:00', TIME '17:00'), ('bergen_pipes',   'thu', TRUE, TIME '08:00', TIME '17:00'),
    ('bergen_pipes',   'fri', TRUE, TIME '08:00', TIME '17:00'),
    ('kellerelectric', 'mon', TRUE, TIME '08:00', TIME '16:30'), ('kellerelectric', 'tue', TRUE, TIME '08:00', TIME '16:30'),
    ('kellerelectric', 'wed', TRUE, TIME '08:00', TIME '16:30'), ('kellerelectric', 'thu', TRUE, TIME '08:00', TIME '16:30'),
    -- Part-time: Tuesday, Thursday and Saturday only
    ('brightwire',     'tue', TRUE, TIME '09:00', TIME '15:00'), ('brightwire',     'thu', TRUE, TIME '09:00', TIME '15:00'),
    ('brightwire',     'sat', TRUE, TIME '08:00', TIME '12:00'), ('brightwire',     'mon', FALSE, NULL, NULL),
    ('vance_hvac',     'mon', TRUE, TIME '07:30', TIME '17:30'), ('vance_hvac',     'tue', TRUE, TIME '07:30', TIME '17:30'),
    ('vance_hvac',     'wed', TRUE, TIME '07:30', TIME '17:30'), ('vance_hvac',     'thu', TRUE, TIME '07:30', TIME '17:30'),
    ('vance_hvac',     'fri', TRUE, TIME '07:30', TIME '17:30'), ('vance_hvac',     'sat', TRUE, TIME '08:00', TIME '12:00'),
    ('coolbreeze_hvac','mon', TRUE, TIME '08:00', TIME '16:00'), ('coolbreeze_hvac','wed', TRUE, TIME '08:00', TIME '16:00'),
    ('coolbreeze_hvac','fri', TRUE, TIME '08:00', TIME '16:00'),
    ('oakwood_trim',   'mon', TRUE, TIME '08:00', TIME '17:00'), ('oakwood_trim',   'tue', TRUE, TIME '08:00', TIME '17:00'),
    ('oakwood_trim',   'wed', TRUE, TIME '08:00', TIME '17:00'), ('oakwood_trim',   'thu', TRUE, TIME '08:00', TIME '17:00'),
    ('oakwood_trim',   'fri', TRUE, TIME '08:00', TIME '17:00'),
    ('summit_roofing', 'mon', TRUE, TIME '06:30', TIME '15:00'), ('summit_roofing', 'tue', TRUE, TIME '06:30', TIME '15:00'),
    ('summit_roofing', 'wed', TRUE, TIME '06:30', TIME '15:00'), ('summit_roofing', 'thu', TRUE, TIME '06:30', TIME '15:00'),
    ('summit_roofing', 'fri', TRUE, TIME '06:30', TIME '15:00'), ('summit_roofing', 'sat', TRUE, TIME '07:00', TIME '12:00'),
    ('tile_masters',   'mon', TRUE, TIME '08:00', TIME '16:00'), ('tile_masters',   'tue', TRUE, TIME '08:00', TIME '16:00'),
    ('tile_masters',   'wed', TRUE, TIME '08:00', TIME '16:00'), ('tile_masters',   'thu', TRUE, TIME '08:00', TIME '16:00'),
    ('tile_masters',   'fri', TRUE, TIME '08:00', TIME '16:00')
) AS d(username, day, available, start_time, end_time) ON d.username = u.username;

-- Days off and a vacation week.
INSERT INTO contractor_time_off (contractor_id, off_date)
SELECT u.id, CURRENT_DATE + d.offset_days
FROM users u
JOIN (VALUES
    ('dave_plumbing', 3), ('dave_plumbing', 4),
    ('oakwood_trim', 7), ('oakwood_trim', 8), ('oakwood_trim', 9), ('oakwood_trim', 10), ('oakwood_trim', 11),
    ('kellerelectric', 1)
) AS d(username, offset_days) ON d.username = u.username;

-- ---------------------------------------------------------------------------
-- Project requests
-- ---------------------------------------------------------------------------

INSERT INTO project_requests (customer_id, trade, description, location, status, created_at)
SELECT c.id, p.trade, p.description, p.location, p.status, now() - make_interval(days => p.age_days)
FROM users c
JOIN (VALUES
    -- p1 finished job
    (1, 'testuser', 'Plumbing', 'The kitchen sink drain is clogged and the pipe under it leaks.', '16001', 'awarded', 40),
    -- p2 finished job
    (2, 'testuser', 'Electrical', 'Add a 240V circuit and an EV charger in the garage.', '16001', 'awarded', 35),
    -- p3 job in progress
    (3, 'maria_g', 'HVAC', 'Furnace is 20 years old and short cycles. Replace furnace and check the ductwork.', '16057', 'awarded', 20),
    -- p4 job on hold
    (4, 'james_k', 'General Carpentry', 'Rebuild the back deck stairs and replace two rotten boards.', '16066', 'awarded', 15),
    -- p5 open, two quotes waiting
    (5, 'testuser', 'Tiling/Flooring', 'Retile a small bathroom floor and the shower walls.', '16001', 'open', 6),
    -- p6 open, no quotes yet
    (6, 'priya_s', 'Plumbing', 'Water heater is leaking at the bottom and needs replacing.', '16057', 'open', 2),
    -- p7 open, one quote waiting
    (7, 'maria_g', 'Electrical', 'Several outlets in the living room stopped working.', '16057', 'open', 3),
    -- p8 finished job
    (8, 'priya_s', 'General Carpentry', 'Roof leak above the kitchen; a few shingles blew off.', '16001', 'awarded', 60)
) AS p(ord, username, trade, description, location, status, age_days) ON p.username = c.username
ORDER BY p.ord;

-- A handy way to refer to the projects above by their number (ord).
CREATE TEMP TABLE demo_projects AS
SELECT row_number() OVER (ORDER BY id) AS ord, id, customer_id FROM project_requests;

-- ---------------------------------------------------------------------------
-- Quotes: sent, accepted and declined
-- ---------------------------------------------------------------------------

INSERT INTO quotes (contractor_id, customer_id, project_request_id, job_title, description, price,
                    estimated_days, hours, start_date, status, created_at)
SELECT k.id, p.customer_id, p.id, q.title, q.description, q.price, q.days, q.hours,
       CURRENT_DATE + q.start_offset, q.status, now() - make_interval(days => q.age_days)
FROM (VALUES
    (1, 'dave_plumbing',  'Clear drain and replace P-trap', 'Snake the drain, replace the leaking P-trap and test.', 240.00, 1, 3, -30, 'accepted', 38),
    (1, 'bergen_pipes',   'Drain repair', 'Clear the clog and reseal the trap.', 310.00, 1, 4, -30, 'declined', 37),
    (2, 'kellerelectric', 'EV charger circuit', 'New 50A breaker, 240V circuit and charger mount.', 1450.00, 2, 12, -25, 'accepted', 33),
    (2, 'brightwire',     'Garage EV circuit', 'Run a 240V circuit and install a hardwired charger.', 1600.00, 2, 14, -25, 'declined', 33),
    (3, 'vance_hvac',     'Furnace replacement', 'Remove old furnace, install 96% AFUE unit, seal ducts.', 5200.00, 3, 24, -1, 'accepted', 18),
    (3, 'coolbreeze_hvac','Heat pump option', 'Replace the furnace with a heat pump and backup heat.', 7800.00, 4, 30, 2, 'declined', 17),
    (4, 'oakwood_trim',   'Deck stair rebuild', 'New stringers, treads and two deck boards.', 980.00, 2, 14, -3, 'accepted', 12),
    (5, 'tile_masters',   'Bathroom floor and shower tile', 'Remove old tile, waterproof, retile floor and shower walls.', 3400.00, 5, 36, 7, 'sent', 4),
    (5, 'floorcraft',     'Bathroom floor tile', 'Retile the bathroom floor only; shower walls not included.', 1250.00, 2, 14, 5, 'sent', 3),
    (7, 'kellerelectric', 'Outlet troubleshooting', 'Find the open neutral, replace failed outlets.', 280.00, 1, 3, 4, 'sent', 1),
    (8, 'summit_roofing', 'Shingle and flashing repair', 'Replace missing shingles and reseal the vent flashing.', 650.00, 1, 6, -50, 'accepted', 58),
    (8, 'oakwood_trim',   'Roof patch', 'Patch the damaged section.', 900.00, 2, 10, -50, 'declined', 57)
) AS q(project_ord, contractor, title, description, price, days, hours, start_offset, status, age_days)
JOIN demo_projects p ON p.ord = q.project_ord
JOIN users k ON k.username = q.contractor;

-- One direct quote, not tied to a project request.
INSERT INTO quotes (contractor_id, customer_id, job_title, description, price, estimated_days, hours, start_date, status)
SELECT k.id, c.id, 'Smart thermostat install', 'Install and set up a smart thermostat with C-wire adapter.',
       185.00, 1, 2, CURRENT_DATE + 9, 'sent'
FROM users k, users c WHERE k.username = 'coolbreeze_hvac' AND c.username = 'james_k';

-- ---------------------------------------------------------------------------
-- Schedules for accepted jobs, plus bergen_pipes fully scheduled for 3 weeks
-- (a direct accepted quote), so matching shows a contractor filtered out.
-- ---------------------------------------------------------------------------

INSERT INTO quotes (contractor_id, customer_id, job_title, description, price, estimated_days, hours, start_date, status)
SELECT k.id, c.id, 'Commercial repipe', 'Repipe a small office building.', 18500.00, 21, 160, CURRENT_DATE - 2, 'accepted'
FROM users k, users c WHERE k.username = 'bergen_pipes' AND c.username = 'james_k';

INSERT INTO scheduled_jobs (quote_id, contractor_id, customer_id, scheduled_date, duration_days, start_time, end_time)
SELECT q.id, q.contractor_id, q.customer_id, q.start_date, q.estimated_days, s.start_time, s.end_time
FROM quotes q
JOIN users k ON k.id = q.contractor_id
JOIN (VALUES
    ('dave_plumbing',  TIME '08:00', TIME '11:00'),
    ('kellerelectric', TIME '08:00', TIME '15:00'),
    ('vance_hvac',     TIME '07:30', TIME '16:30'),
    ('oakwood_trim',   TIME '08:00', TIME '15:00'),
    ('summit_roofing', TIME '07:00', TIME '13:00'),
    ('bergen_pipes',   TIME '08:00', TIME '16:00')
) AS s(username, start_time, end_time) ON s.username = k.username
WHERE q.status = 'accepted';

-- ---------------------------------------------------------------------------
-- Job status history (newest row per job is its current status)
-- ---------------------------------------------------------------------------

INSERT INTO job_status_updates (quote_id, status, note, created_at)
SELECT q.id, h.status, h.note, now() - make_interval(days => h.age_days)
FROM quotes q
JOIN users k ON k.id = q.contractor_id
JOIN (VALUES
    ('dave_plumbing',  1, 'scheduled',   'Scheduled for the morning.',                      31),
    ('dave_plumbing',  2, 'in_progress', 'On site, drain cleared.',                      30),
    ('dave_plumbing',  3, 'completed',   'New P-trap installed, no leaks.',              30),
    ('kellerelectric', 1, 'scheduled',   'Permit pulled.',                               26),
    ('kellerelectric', 2, 'in_progress', 'Circuit run, charger mounted.',                25),
    ('kellerelectric', 3, 'completed',   'Passed inspection. Charger working.',          23),
    ('summit_roofing', 1, 'scheduled',   'Weather looks clear.',                         51),
    ('summit_roofing', 2, 'completed',   'Shingles replaced and flashing sealed.',       50),
    ('vance_hvac',     1, 'scheduled',   'Unit ordered.',                                 5),
    ('vance_hvac',     2, 'in_progress', 'Old furnace removed, new unit going in.',        1),
    ('oakwood_trim',   1, 'scheduled',   'Lumber delivered.',                             4),
    ('oakwood_trim',   2, 'on_hold',     'Waiting for the customer to pick a stain color.', 2),
    ('bergen_pipes',   1, 'in_progress', 'Week one of the repipe.',                       1)
) AS h(username, step, status, note, age_days) ON h.username = k.username
WHERE q.status = 'accepted'
ORDER BY q.id, h.step;

-- ---------------------------------------------------------------------------
-- Ratings: only where the contractor COMPLETED a job for that customer,
-- matching the rule the app enforces (RatingService).
-- ---------------------------------------------------------------------------

INSERT INTO ratings (contractor_id, customer_id, stars, comment)
SELECT q.contractor_id, q.customer_id, r.stars, r.comment
FROM quotes q
JOIN users k ON k.id = q.contractor_id
JOIN (VALUES
    ('dave_plumbing',  5, 'Fast, tidy and explained the fix.'),
    ('kellerelectric', 5, 'Handled the permit and inspection for us.'),
    ('summit_roofing', 4, 'Good repair; showed up a day late.')
) AS r(username, stars, comment) ON r.username = k.username
WHERE q.status = 'accepted'
  AND (SELECT h.status FROM job_status_updates h WHERE h.quote_id = q.id ORDER BY h.id DESC LIMIT 1) = 'completed';

-- ---------------------------------------------------------------------------
-- Contracts: one fully signed, one waiting for the customer
-- ---------------------------------------------------------------------------

INSERT INTO contracts (contractor_id, customer_id, quote_id, project_name, contractor_name, customer_name,
                       description, cost, start_date, end_date, terms, status,
                       contractor_signature, customer_signature, contractor_signed_at, customer_signed_at)
SELECT q.contractor_id, q.customer_id, q.id, q.job_title, k.full_name, c.full_name, q.description, q.price,
       q.start_date, q.start_date + q.estimated_days - 1,
       E'Payment due on completion.\nWork guaranteed for one year.\nChanges need written approval from both parties.',
       x.status, k.full_name, CASE WHEN x.status = 'signed' THEN c.full_name END,
       now() - make_interval(days => x.age_days),
       CASE WHEN x.status = 'signed' THEN now() - make_interval(days => x.age_days - 1) END
FROM quotes q
JOIN users k ON k.id = q.contractor_id
JOIN users c ON c.id = q.customer_id
JOIN (VALUES
    ('kellerelectric', 'signed', 30),
    ('vance_hvac', 'awaiting_customer', 10)
) AS x(username, status, age_days) ON x.username = k.username
WHERE q.status = 'accepted';

-- ---------------------------------------------------------------------------
-- Material estimates (on the open tile project)
-- ---------------------------------------------------------------------------

INSERT INTO material_estimates (contractor_id, project_request_id, total_cost)
SELECT k.id, p.id, 0 FROM users k, demo_projects p WHERE k.username = 'tile_masters' AND p.ord = 5;

INSERT INTO material_estimate_items (estimate_id, item_index, name, quantity, unit_cost, description)
SELECT e.id, i.idx, i.name, i.qty, i.cost, i.description
FROM material_estimates e
JOIN users k ON k.id = e.contractor_id AND k.username = 'tile_masters'
CROSS JOIN (VALUES
    (0, 'Porcelain floor tile (sq ft)', 45.000, 4.25, '12x24 matte grey'),
    (1, 'Wall tile (sq ft)',            80.000, 3.10, '3x6 white subway'),
    (2, 'Waterproofing membrane',        1.000, 189.00, 'Shower wall kit'),
    (3, 'Thinset and grout',             6.000, 22.50, NULL)
) AS i(idx, name, qty, cost, description);

UPDATE material_estimates e
SET total_cost = (SELECT sum(round(i.quantity * i.unit_cost, 2)) FROM material_estimate_items i WHERE i.estimate_id = e.id);

-- ---------------------------------------------------------------------------
-- Favorites
-- ---------------------------------------------------------------------------

INSERT INTO favorites (customer_id, contractor_id)
SELECT c.id, k.id
FROM (VALUES
    ('testuser', 'dave_plumbing'), ('testuser', 'tile_masters'),
    ('maria_g', 'vance_hvac'), ('priya_s', 'summit_roofing')
) AS f(customer, contractor)
JOIN users c ON c.username = f.customer
JOIN users k ON k.username = f.contractor;

DROP TABLE demo_projects;
