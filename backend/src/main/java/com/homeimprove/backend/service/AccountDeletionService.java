package com.homeimprove.backend.service;

import com.homeimprove.backend.model.User;
import com.homeimprove.backend.model.WorkPhoto;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.repository.WorkPhotoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Deleting an account (the "D" in CRUD for users).
 *
 * The person must be logged in as that account and type their password again.
 * An account is only deleted when nothing the other side depends on would be
 * lost: no accepted job (as customer or contractor), no scheduled schedule and no
 * contract. Those records belong to both people, so they are kept and the
 * deletion is refused with a message saying why.
 *
 * When it is allowed, everything that belongs only to this account goes with it
 * in one transaction: ratings given or received, material estimates, project
 * requests and their unanswered quotes and photos, quotes sent, favorites,
 * availability, days off and work photos. The work photo files are returned so
 * the caller can remove them from disk once the transaction has committed.
 */
@Service
public class AccountDeletionService {

    private final UserRepository users;
    private final WorkPhotoRepository photos;
    private final WorkPhotoService photoFiles;
    private final JdbcClient db;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AccountDeletionService(UserRepository users, WorkPhotoRepository photos, WorkPhotoService photoFiles,
                                  JdbcClient db) {
        this.users = users;
        this.photos = photos;
        this.photoFiles = photoFiles;
        this.db = db;
    }

    /**
     * Deletes the logged-in user's own account after checking their password.
     *
     * @param sessionUserId the id from the login session (never from the request body)
     * @param accountId     the id in the URL; must be the same account
     * @param password      the account's password, typed again to confirm
     * @return the work photo files to delete from disk after the commit
     */
    @Transactional
    public List<Path> delete(Long sessionUserId, Long accountId, String password) {
        if (sessionUserId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Your login has expired. Log in again to delete your account.");
        }
        if (!sessionUserId.equals(accountId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only delete your own account.");
        }
        // Lock the account so nothing new can be attached to it while it is checked and deleted.
        db.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(accountId).query(Long.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That account no longer exists."));
        User user = users.findById(accountId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "That account no longer exists."));
        if (!passwordMatches(password, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "That password is not correct.");
        }

        String blocker = blocker(accountId);
        if (blocker != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Your account cannot be deleted because you have "
                    + blocker + ". Those records belong to the other person too, so they are kept.");
        }

        List<Path> files = new ArrayList<>();
        for (WorkPhoto photo : photos.findByContractorIdOrderByIdAsc(accountId)) {
            photoFiles.fileFor(photo).ifPresent(files::add);
        }

        // These two tables have no ON DELETE CASCADE, so their rows go first.
        db.sql("DELETE FROM ratings WHERE customer_id = ? OR contractor_id = ?")
                .params(accountId, accountId).update();
        db.sql("""
                DELETE FROM material_estimates
                WHERE contractor_id = ?
                   OR project_request_id IN (SELECT id FROM project_requests WHERE customer_id = ?)
                """).params(accountId, accountId).update();
        // Everything else (work photos, projects, quotes, favorites, availability, days off) cascades.
        db.sql("DELETE FROM users WHERE id = ?").param(accountId).update();
        return files;
    }

    /** What, if anything, stops this account from being deleted, in words; null when nothing does. */
    String blocker(Long accountId) {
        long jobs = db.sql("SELECT count(*) FROM quotes WHERE status = 'accepted' AND (customer_id = ? OR contractor_id = ?)")
                .params(accountId, accountId).query(Long.class).single();
        if (jobs > 0) {
            return jobs + " accepted job" + (jobs == 1 ? "" : "s");
        }
        long contracts = db.sql("SELECT count(*) FROM contracts WHERE customer_id = ? OR contractor_id = ?")
                .params(accountId, accountId).query(Long.class).single();
        if (contracts > 0) {
            return contracts + " contract" + (contracts == 1 ? "" : "s");
        }
        long scheduled = db.sql("SELECT count(*) FROM scheduled_jobs WHERE customer_id = ? OR contractor_id = ?")
                .params(accountId, accountId).query(Long.class).single();
        if (scheduled > 0) {
            return scheduled + " scheduled job" + (scheduled == 1 ? "" : "s");
        }
        return null;
    }

    /** Same rule as logging in: a BCrypt hash, or an older plain-text demo password. */
    private boolean passwordMatches(String typed, String stored) {
        if (typed == null || typed.isEmpty() || stored == null) {
            return false;
        }
        boolean hashed = stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$");
        return hashed ? encoder.matches(typed, stored) : stored.equals(typed);
    }
}
