package com.homeimprove.backend.service;

import com.homeimprove.backend.model.UserResponse;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Job status tracking for accepted quotes.
 *
 * A job's history is the list of rows in job_status_updates; the newest one is its
 * current status. Only the job's contractor can add an update, an on-hold update needs
 * a reason, and a repeated identical update (for example after a lost response) is
 * not saved twice. Customers and contractors read the same history, so both see
 * exactly where a job stands.
 */
@Service
public class JobStatusService {
    public record Job(long id, String title, String customerUsername, LocalDate scheduledDate, String status) {}
    public record History(long id, String status, String note, OffsetDateTime at) {}
    public record ViewedJob(long id, String title, String customerUsername, String contractorUsername, String trade,
                            LocalDate scheduledDate, int durationDays, List<History> history) {
        public String getStatus() { return history.isEmpty() ? "scheduled" : history.getFirst().status(); }
    }
    public record View(UserResponse user, List<ViewedJob> jobs) {}
    public record Change(String status, String note) {}

    private static final Set<String> STATUSES = Set.of("scheduled", "in_progress", "on_hold", "completed");
    private static final String ASSIGNED = """
            SELECT q.id, q.job_title AS title, u.username AS customer_username, CASE WHEN s.cancelled THEN NULL ELSE COALESCE(s.scheduled_date, q.start_date) END AS scheduled_date,
                   COALESCE((SELECT h.status FROM job_status_updates h
                             WHERE h.quote_id = q.id ORDER BY h.id DESC LIMIT 1), 'scheduled') AS status
            FROM quotes q JOIN users u ON u.id = q.customer_id
            LEFT JOIN scheduled_jobs s ON s.quote_id = q.id
            WHERE q.contractor_id = ? AND q.status = 'accepted'
            """;
    private final JdbcClient db;
    private final UserRepository users;

    private final WorkPhotoService photos;

    public JobStatusService(JdbcClient db, UserRepository users, WorkPhotoService photos) {
        this.photos = photos;
        this.db = db;
        this.users = users;
    }

    private void requireContractor(Long id) {
        if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in to update job status.");
        var user = users.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in again to update job status."));
        if (!"contractor".equals(user.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only contractors can update job status.");
        }
    }

    public List<Job> list(Long userId) {
        requireContractor(userId);
        return db.sql(ASSIGNED + " ORDER BY q.start_date, q.id").param(userId).query(Job.class).list();
    }

    @Transactional(readOnly = true)
    public View view(Long userId) {
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in to see job status.");
        var user = users.findById(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in again to see job status."));
        String ownerColumn = switch (user.getRole()) {
            case "customer" -> "q.customer_id";
            case "contractor" -> "q.contractor_id";
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account cannot view job status.");
        };
        var jobs = db.sql("""
                SELECT q.id, q.job_title, CASE WHEN s.cancelled THEN NULL ELSE COALESCE(s.scheduled_date, q.start_date) END AS start_date,
                       COALESCE(s.duration_days, q.estimated_days) AS estimated_days, customer.username AS customer,
                       contractor.username AS contractor, contractor.trade,
                       h.id AS update_id, h.status, h.note, h.created_at
                FROM quotes q
                JOIN users customer ON customer.id = q.customer_id
                JOIN users contractor ON contractor.id = q.contractor_id
                LEFT JOIN scheduled_jobs s ON s.quote_id = q.id
                LEFT JOIN job_status_updates h ON h.quote_id = q.id
                WHERE q.status = 'accepted' AND %s = ?
                ORDER BY q.start_date, q.id, h.id DESC
                """.formatted(ownerColumn)).param(userId).query(rs -> {
            List<ViewedJob> result = new ArrayList<>();
            while (rs.next()) {
                long id = rs.getLong("id");
                if (result.isEmpty() || result.getLast().id() != id) {
                    result.add(new ViewedJob(id, rs.getString("job_title"), rs.getString("customer"),
                            rs.getString("contractor"), rs.getString("trade"), rs.getObject("start_date", LocalDate.class),
                            rs.getInt("estimated_days"), new ArrayList<>()));
                }
                Long updateId = rs.getObject("update_id", Long.class);
                if (updateId != null) {
                    result.getLast().history().add(new History(updateId, rs.getString("status"), rs.getString("note"),
                            rs.getObject("created_at", OffsetDateTime.class)));
                }
            }
            return result;
        });
        return new View(UserResponse.from(user, photos.idsFor(userId)), jobs);
    }

    @Transactional
    public Job update(Long userId, long quoteId, Change change) {
        requireContractor(userId);
        if (quoteId <= 0 || change == null || change.status() == null || !STATUSES.contains(change.status())) {
            throw new IllegalArgumentException("Choose a job and a valid status.");
        }
        String note = change.note() == null ? "" : change.note().strip();
        if (note.length() > 300 || ("on_hold".equals(change.status()) && note.isBlank())) {
            throw new IllegalArgumentException("Use up to 300 characters and include a reason for an on-hold job.");
        }
        // Keep the accepted assignment locked until the history entry commits.
        var job = db.sql(ASSIGNED + " AND q.id = ? FOR UPDATE OF q").params(userId, quoteId)
                .query(Job.class).optional().orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "That assigned job is unavailable."));
        // A repeat after a lost response should not add the same history entry twice.
        db.sql("""
                INSERT INTO job_status_updates (quote_id, status, note)
                SELECT ?, ?, ? WHERE NOT EXISTS (
                    SELECT 1 FROM (SELECT status, note FROM job_status_updates
                                   WHERE quote_id = ? ORDER BY id DESC LIMIT 1) latest
                    WHERE latest.status = ? AND latest.note = ?)
                """).params(quoteId, change.status(), note, quoteId, change.status(), note).update();
        return new Job(job.id(), job.title(), job.customerUsername(), job.scheduledDate(), change.status());
    }
}
