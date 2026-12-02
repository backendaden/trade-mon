package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

/**
 * Database access for scheduled jobs (scheduled_jobs plus the accepted quote each one belongs to).
 *
 * Written with {@link JdbcClient} and bound parameters because it joins several
 * tables. {@code VIEW} is the shared query that turns an accepted quote into a
 * job with its schedule and latest status. {@link #lockContractor} is taken first
 * by every schedule and availability change, so two changes for the same
 * contractor can never overlap. {@link #reservations} feeds both the clash checks
 * and matching's availability count.
 */
@Repository
public class ScheduledJobRepository {
    private final JdbcClient db;
    public ScheduledJobRepository(JdbcClient db) { this.db = db; }
    private static final String VIEW = """
        SELECT q.id, q.contractor_id, q.customer_id, q.job_title AS title,
               c.username AS contractor_username, u.username AS customer_username, c.trade,
               CASE WHEN s.cancelled THEN NULL ELSE s.scheduled_date END AS scheduled_date,
               CASE WHEN s.cancelled THEN NULL ELSE s.end_date END AS end_date,
               CASE WHEN s.cancelled THEN NULL ELSE s.start_time END AS start_time,
               CASE WHEN s.cancelled THEN NULL ELSE s.end_time END AS end_time,
               COALESCE(s.duration_days, q.estimated_days) AS duration_days, CASE WHEN s.cancelled THEN NULL ELSE s.duration_minutes END AS duration_minutes,
               COALESCE(s.version, 0) AS version,
               COALESCE((SELECT h.status FROM job_status_updates h WHERE h.quote_id = q.id
                         ORDER BY h.id DESC LIMIT 1), 'scheduled') AS status
        FROM quotes q JOIN users c ON c.id = q.contractor_id JOIN users u ON u.id = q.customer_id
        LEFT JOIN scheduled_jobs s ON s.quote_id = q.id
        WHERE q.status = 'accepted'
        """;

    /** All schedule and availability writers acquire this same lock FIRST.
     * READ COMMITTED queries after waiting see the preceding writer's commit.
     * This works across threads, browser sessions, and application instances. */
    public void lockContractor(long id) {
        db.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(id).query(Long.class).single();
    }
    public boolean lockAcceptedQuote(long owner, long quote) {
        return db.sql("SELECT id FROM quotes WHERE id = ? AND contractor_id = ? AND status = 'accepted' FOR UPDATE")
            .params(quote, owner).query(Long.class).optional().isPresent();
    }
    public List<ScheduledJob> list(long owner, boolean contractor) {
        return db.sql(VIEW + (contractor ? " AND q.contractor_id = ?" : " AND q.customer_id = ?")
            + " ORDER BY s.scheduled_date NULLS LAST, s.start_time, q.id")
            .param(owner).query(ScheduledJob.class).list();
    }
    public Optional<ScheduledJob> find(long quote) {
        return db.sql(VIEW + " AND q.id = ?").param(quote).query(ScheduledJob.class).optional();
    }
    public record Reservation(long quoteId, String title, LocalDate scheduledDate, LocalDate endDate,
                              LocalTime startTime, LocalTime endTime) {}

    /** Read the reservations themselves, without filtering by quote or job status. */
    public List<Reservation> reservations(long contractor) {
        return db.sql("""
            SELECT s.quote_id, q.job_title AS title, s.scheduled_date, s.end_date, s.start_time, s.end_time
            FROM scheduled_jobs s JOIN quotes q ON q.id = s.quote_id
            WHERE NOT s.cancelled AND s.contractor_id = ? ORDER BY s.scheduled_date, s.start_time, s.quote_id
            """).param(contractor).query(Reservation.class).list();
    }
    public Optional<String> conflict(long contractor, long quote, LocalDate start, LocalDate end,
                                      LocalTime from, LocalTime to) {
        // All saved reservations block time, including on-hold/completed jobs.
        return db.sql("""
            SELECT q.job_title FROM scheduled_jobs s JOIN quotes q ON q.id = s.quote_id
            WHERE NOT s.cancelled AND s.contractor_id = ? AND s.quote_id <> ?
              AND s.scheduled_date <= ? AND s.end_date >= ?
              AND s.start_time < ? AND s.end_time > ? LIMIT 1
            """).params(contractor, quote, end, start, to, from).query(String.class).optional();
    }
    public void save(long quote, long contractor, long customer, ScheduleJobRequest r) {
        db.sql("""
            INSERT INTO scheduled_jobs (quote_id, contractor_id, customer_id, scheduled_date,
                                        duration_days, start_time, end_time)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (quote_id) DO UPDATE SET scheduled_date = EXCLUDED.scheduled_date,
                duration_days = EXCLUDED.duration_days, start_time = EXCLUDED.start_time,
                end_time = EXCLUDED.end_time, cancelled = false, version = scheduled_jobs.version + 1, updated_at = now()
            """).params(quote, contractor, customer, r.scheduledDate(), r.durationDays(), r.startTime(), r.endTime()).update();
    }
    public void cancelSchedule(long quote) {
        db.sql("UPDATE scheduled_jobs SET cancelled = true, version = version + 1, updated_at = now() WHERE quote_id = ?")
            .param(quote).update();
    }
    public void history(long quote, String status, String note) {
        db.sql("INSERT INTO job_status_updates (quote_id, status, note) VALUES (?, ?, ?)")
            .params(quote, status, note).update();
    }
}
