-- Run against the existing configured database. No rows are changed.
BEGIN;
SET LOCAL lock_timeout = '5s';
CREATE TABLE IF NOT EXISTS contractor_availability (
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

CREATE TABLE IF NOT EXISTS contractor_time_off (
    contractor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    off_date DATE NOT NULL,
    PRIMARY KEY (contractor_id, off_date)
);


COMMIT;
