-- Read-only preflight for add_v4_record_integrity.sql. Empty result sets mean no conflicts.
BEGIN READ ONLY;
SELECT id, status FROM project_requests WHERE status NOT IN ('open', 'awarded');
SELECT id, status, hours FROM quotes
WHERE status NOT IN ('sent', 'accepted', 'declined') OR (hours IS NOT NULL AND hours NOT BETWEEN 1 AND 2000);
SELECT customer_id, contractor_id, count(*) AS count, array_agg(id ORDER BY id) AS rating_ids
FROM ratings GROUP BY customer_id, contractor_id HAVING count(*) > 1;
SELECT id FROM ratings WHERE customer_id = contractor_id OR stars NOT BETWEEN 1 AND 5;
SELECT q.id AS quote_id, q.customer_id, p.customer_id AS project_customer
FROM quotes q JOIN project_requests p ON p.id = q.project_request_id
WHERE q.customer_id <> p.customer_id;
SELECT c.id AS contract_id, c.quote_id FROM contracts c JOIN quotes q ON q.id = c.quote_id
WHERE c.customer_id <> q.customer_id OR c.contractor_id <> q.contractor_id;
SELECT s.quote_id FROM scheduled_jobs s JOIN quotes q ON q.id = s.quote_id
WHERE s.customer_id <> q.customer_id OR s.contractor_id <> q.contractor_id;
-- Role rules remain enforced by the existing services; account/security behavior is unchanged.
SELECT r.id AS rating_id FROM ratings r
JOIN users c ON c.id = r.customer_id JOIN users t ON t.id = r.contractor_id
WHERE c.role <> 'customer' OR t.role <> 'contractor';
SELECT e.id AS estimate_id FROM material_estimates e
WHERE e.total_cost <> coalesce((SELECT sum(round(i.quantity * i.unit_cost, 2))
    FROM material_estimate_items i WHERE i.estimate_id = e.id), 0)
    OR NOT EXISTS (SELECT 1 FROM material_estimate_items i WHERE i.estimate_id = e.id);
ROLLBACK;
