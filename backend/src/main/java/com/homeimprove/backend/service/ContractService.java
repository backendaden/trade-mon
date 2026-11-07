package com.homeimprove.backend.service;

import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Service
public class ContractService {
    public record Draft(String projectName, String customerUsername, String customerName, String contractorName,
                        String description, BigDecimal cost, LocalDate startDate, LocalDate endDate, String terms) {}
    public record Signing(String fullName, Boolean agreed) {}
    public record Contract(long id, long customerId, long contractorId, String customerUsername,
                           String projectName, String customerName, String contractorName, String description,
                           BigDecimal cost, LocalDate startDate, LocalDate endDate, String terms, String status,
                           String signatureName, OffsetDateTime signedAt) {}

    private static final String SELECT = """
            SELECT c.*, u.username AS customer_username FROM project_contracts c
            JOIN users u ON u.id = c.customer_id
            """;
    private final JdbcClient db;
    private final UserRepository users;

    public ContractService(JdbcClient db, UserRepository users) {
        this.db = db;
        this.users = users;
    }

    private User account(Long id) {
        if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in to access contracts.");
        return users.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in again to access contracts."));
    }

    private static void requireRole(User user, String role) {
        if (!role.equals(user.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This action requires a " + role + " account.");
        }
    }

    public List<Contract> list(Long userId) {
        var user = account(userId);
        String ownerColumn = switch (user.getRole()) {
            case "customer" -> "c.customer_id";
            case "contractor" -> "c.contractor_id";
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account cannot view contracts.");
        };
        return db.sql(SELECT + " WHERE " + ownerColumn + " = ? ORDER BY c.id DESC")
                .param(userId).query(Contract.class).list();
    }

    private static String required(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Complete every contract field.");
        return value.strip();
    }

    @Transactional
    public long create(Long userId, Draft draft) {
        requireRole(account(userId), "contractor");
        var customer = users.findByUsername(required(draft.customerUsername()))
                .filter(u -> "customer".equals(u.getRole()))
                .orElseThrow(() -> new IllegalArgumentException("Enter an existing customer's username."));
        var cost = draft.cost();
        if (cost == null || cost.signum() <= 0 || cost.scale() > 2 ||
                cost.compareTo(new BigDecimal("1000000000000")) >= 0) {
            throw new IllegalArgumentException("Enter a positive cost with up to 12 whole digits and 2 decimal places.");
        }
        if (draft.startDate() == null || draft.endDate() == null || draft.endDate().isBefore(draft.startDate())) {
            throw new IllegalArgumentException("Completion must be on or after the start date.");
        }
        return db.sql("""
                INSERT INTO project_contracts (contractor_id, customer_id, project_name, customer_name,
                    contractor_name, description, cost, start_date, end_date, terms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """).params(userId, customer.getId(), required(draft.projectName()), required(draft.customerName()),
                        required(draft.contractorName()), required(draft.description()), cost,
                        draft.startDate(), draft.endDate(), required(draft.terms())).query(Long.class).single();
    }

    @Transactional
    public Contract sign(Long userId, long id, Signing signing) {
        var customer = account(userId);
        requireRole(customer, "customer");
        // Lock the owned row through commit so a simultaneous submission sees the signed status.
        var contract = db.sql(SELECT + " WHERE c.id = ? AND c.customer_id = ? FOR UPDATE OF c")
                .params(id, userId).query(Contract.class).optional().orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Contract unavailable."));
        if ("Signed".equals(contract.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This contract has already been signed.");
        }
        String name = required(signing.fullName());
        String expected = customer.getFullName();
        if (expected == null || expected.isBlank()) expected = contract.customerName();
        if (name.length() > 100 || !name.equalsIgnoreCase(expected.strip())) {
            throw new IllegalArgumentException("Enter the full name on your customer account.");
        }
        if (!Boolean.TRUE.equals(signing.agreed())) throw new IllegalArgumentException("Agree to the contract terms.");
        db.sql("""
                UPDATE project_contracts SET signature_name = ?, signed_at = CURRENT_TIMESTAMP, status = 'Signed'
                WHERE id = ?
                """).params(name, id).update();
        return db.sql(SELECT + " WHERE c.id = ?").param(id).query(Contract.class).single();
    }
}
