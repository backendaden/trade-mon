-- Contract terms written as part of a quote. When the customer accepts the
-- quote, the contract is built from it and these terms, so sending a quote and
-- drafting its contract are now one step.
-- For a database that already exists. Run it as:
--   psql -U postgres -f database/add_quote_terms.sql
-- A fresh database does not need this; database/schema.sql already includes it.

\c homeimprove

ALTER TABLE quotes ADD COLUMN IF NOT EXISTS terms VARCHAR(4000);  -- one term per line; null on quotes from before this change
