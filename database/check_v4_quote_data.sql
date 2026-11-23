-- Read-only inspection. Run against the intended database before upgrading.
BEGIN READ ONLY;
SELECT current_database();
SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY table_name;
SELECT c.relname AS table_name, con.conname, pg_get_constraintdef(con.oid)
FROM pg_constraint con JOIN pg_class c ON c.oid = con.conrelid
JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public' AND c.relname IN
    ('quotes', 'project_requests', 'contractor_availability', 'contractor_time_off');
SELECT tablename, indexname, indexdef FROM pg_indexes
WHERE schemaname = 'public' AND tablename IN
    ('quotes', 'project_requests', 'contractor_availability', 'contractor_time_off');
SELECT project_request_id, contractor_id, count(*) AS duplicates, array_agg(id ORDER BY id) AS quote_ids
FROM quotes WHERE project_request_id IS NOT NULL
GROUP BY project_request_id, contractor_id HAVING count(*) > 1;
SELECT project_request_id, count(*) AS accepted_count, array_agg(id ORDER BY id) AS quote_ids
FROM quotes WHERE project_request_id IS NOT NULL AND status = 'accepted'
GROUP BY project_request_id HAVING count(*) > 1;
SELECT p.id, p.status FROM project_requests p
WHERE (p.status = 'awarded') <> EXISTS (
    SELECT 1 FROM quotes q WHERE q.project_request_id = p.id AND q.status = 'accepted');
SELECT q.id AS quote_id FROM quotes q JOIN project_requests p ON p.id = q.project_request_id
WHERE q.customer_id <> p.customer_id;
ROLLBACK;
