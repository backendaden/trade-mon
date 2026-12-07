package com.homeimprove.backend;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.*;
import com.homeimprove.backend.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Deleting an account against the real database: what is removed, and what blocks it. */
@SpringBootTest
@Transactional
@TestPropertySource(properties = "docuseal.api-key=")  // contracts sign by typed name in tests; never call the real DocuSeal API
class AccountDeletionTest {
    @Autowired UserRepository users;
    @Autowired ProjectRequestService projects;
    @Autowired QuoteService quotes;
    @Autowired AccountDeletionService deletion;
    @Autowired JdbcClient db;

    User user(String role) {
        User u = new User(); u.setUsername(UUID.randomUUID().toString().substring(0, 20)); u.setPassword("secret1");
        u.setRole(role); u.setTrade("Plumbing"); return users.saveAndFlush(u);
    }

    ProjectRequestResponse project(User owner) {
        var r = new ProjectRequestRequest(); r.setCustomerId(owner.getId()); r.setTrade("Plumbing");
        r.setDescription("Fix a leak"); r.setLocation("16057"); return projects.open(r);
    }

    QuoteResponse quote(User contractor, Long project) {
        var r = new QuoteRequest(); r.setContractorId(contractor.getId()); r.setProjectRequestId(project);
        r.setJobTitle("Leak"); r.setDescription("Fix the leak"); r.setPrice(new BigDecimal("150.00"));
        r.setEstimatedDays(1); r.setStartDate(LocalDate.now().plusDays(5));
        r.setTerms("Half due at start.\nBalance on completion."); return quotes.submit(r);
    }

    long count(String sql, Long id) {
        return db.sql(sql).param(id).query(Long.class).single();
    }

    @Test
    void anAccountWithOnlyItsOwnDataIsDeletedWithIt() {
        var customer = user("customer");
        var contractor = user("contractor");
        var open = project(customer);
        quote(contractor, open.getId());

        deletion.delete(customer.getId(), customer.getId(), "secret1");

        assertEquals(0L, count("SELECT count(*) FROM users WHERE id = ?", customer.getId()));
        assertEquals(0L, count("SELECT count(*) FROM project_requests WHERE id = ?", open.getId()), "their open project goes with them");
        assertEquals(0L, count("SELECT count(*) FROM quotes WHERE contractor_id = ?", contractor.getId()), "and the quote on it");
        assertEquals(1L, count("SELECT count(*) FROM users WHERE id = ?", contractor.getId()), "the other person is untouched");
    }

    @Test
    void anAcceptedJobBlocksDeletionForBothSides() {
        var customer = user("customer");
        var contractor = user("contractor");
        var q = quote(contractor, project(customer).getId());
        quotes.accept(q.getId(), customer.getId());

        var e = assertThrows(ResponseStatusException.class,
                () -> deletion.delete(customer.getId(), customer.getId(), "secret1"));
        assertEquals(409, e.getStatusCode().value());
        assertTrue(e.getReason().contains("1 accepted job"));
        assertThrows(ResponseStatusException.class,
                () -> deletion.delete(contractor.getId(), contractor.getId(), "secret1"));
        assertTrue(users.findById(customer.getId()).isPresent());
    }

    @Test
    void wrongPasswordOrSomeoneElsesAccountIsRefused() {
        var customer = user("customer");
        var other = user("customer");
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> deletion.delete(customer.getId(), customer.getId(), "wrong")).getStatusCode().value());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> deletion.delete(customer.getId(), other.getId(), "secret1")).getStatusCode().value());
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> deletion.delete(null, customer.getId(), "secret1")).getStatusCode().value());
        assertTrue(users.findById(other.getId()).isPresent());
    }

    @Test
    void ratingsAndEstimatesWithNoCascadeAreRemovedFirst() {
        var customer = user("customer");
        var contractor = user("contractor");
        var open = project(customer);
        db.sql("INSERT INTO ratings (contractor_id, customer_id, stars) VALUES (?, ?, 4)")
                .params(contractor.getId(), customer.getId()).update();
        db.sql("INSERT INTO material_estimates (contractor_id, project_request_id, total_cost) VALUES (?, ?, 0)")
                .params(contractor.getId(), open.getId()).update();

        deletion.delete(contractor.getId(), contractor.getId(), "secret1");

        assertEquals(0L, db.sql("SELECT count(*) FROM ratings WHERE contractor_id = ?").param(contractor.getId())
                .query(Long.class).single());
        assertEquals(0L, db.sql("SELECT count(*) FROM material_estimates WHERE contractor_id = ?").param(contractor.getId())
                .query(Long.class).single());
        assertEquals(1L, count("SELECT count(*) FROM project_requests WHERE id = ?", open.getId()), "the customer's project stays");
        assertEquals(0L, count("SELECT count(*) FROM users WHERE id = ?", contractor.getId()));
    }
}
