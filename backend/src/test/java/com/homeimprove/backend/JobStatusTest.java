package com.homeimprove.backend;

import com.homeimprove.backend.controller.JobStatusController;
import com.homeimprove.backend.controller.QuoteController;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.JobStatusService;
import com.homeimprove.backend.service.QuoteService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
@org.junit.jupiter.api.Tag("job-status-tracking")
class JobStatusTest {
    @Autowired JobStatusService jobs;
    @Autowired QuoteService quotes;
    @Autowired UserRepository users;
    @Autowired JdbcClient db;
    @Autowired EntityManager entityManager;
    private MockMvc mvc;
    private long contractor, customer, other, assigned, pending;

    private long account(String role) {
        User user = new User();
        user.setUsername(UUID.randomUUID().toString());
        user.setPassword("test-only");
        user.setRole(role);
        return users.saveAndFlush(user).getId();
    }

    private long quote(long author, String status) {
        return db.sql("""
                INSERT INTO quotes (contractor_id, customer_id, job_title, description, price, estimated_days, status)
                VALUES (?, ?, 'Repair', 'Repair steps', 100, 1, ?) RETURNING id
                """).params(author, customer, status).query(Long.class).single();
    }

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new JobStatusController(jobs), new QuoteController(quotes)).build();
        contractor = account("contractor");
        other = account("contractor");
        customer = account("customer");
        assigned = quote(contractor, "accepted");
        pending = quote(contractor, "sent");
        quote(other, "accepted");
    }

    private MockHttpSession session(long id) {
        var session = new MockHttpSession();
        session.setAttribute("userId", id);
        return session;
    }

    private MockHttpServletRequestBuilder update(long id, String json) {
        return put("/api/job-status/" + id).header("X-Requested-With", "TradeMon")
                .contentType("application/json").content(json);
    }

    private int countUpdates() {
        return db.sql("SELECT COUNT(*) FROM job_status_updates WHERE quote_id = ?")
                .param(assigned).query(Integer.class).single();
    }

    @Test
    void listsOnlyAcceptedAssignmentsAndReloadsSavedStatusFromANewSession() throws Exception {
        mvc.perform(get("/api/job-status").session(session(contractor)))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(assigned))
                .andExpect(jsonPath("$[0].status").value("scheduled"));
        for (String status : new String[]{"in_progress", "on_hold", "completed", "completed"}) {
            mvc.perform(update(assigned, "{\"status\":\"" + status + "\",\"note\":\" Update \"}")
                    .session(session(contractor))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(status));
        }
        assertEquals(3, countUpdates());
        assertEquals("Update", db.sql("SELECT note FROM job_status_updates WHERE quote_id = ? ORDER BY id DESC LIMIT 1")
                .param(assigned).query(String.class).single());
        mvc.perform(get("/api/job-status").session(session(contractor))).andExpect(jsonPath("$[0].status").value("completed"));
        assertEquals("accepted", db.sql("SELECT status FROM quotes WHERE id = ?").param(assigned).query(String.class).single());
    }

    @Test
    void enforcesSessionRoleAssignmentAndClientHeader() throws Exception {
        String json = "{\"status\":\"completed\"}";
        mvc.perform(update(assigned, json)).andExpect(status().isUnauthorized());
        mvc.perform(update(assigned, json).session(session(customer))).andExpect(status().isForbidden());
        mvc.perform(update(assigned, json).session(session(other)).param("contractorId", Long.toString(contractor)))
                .andExpect(status().isNotFound());
        mvc.perform(update(pending, json).session(session(contractor))).andExpect(status().isNotFound());
        mvc.perform(put("/api/job-status/" + assigned).contentType("application/json").content(json)
                .session(session(contractor))).andExpect(status().isForbidden());
        assertEquals(0, countUpdates());
    }

    @Test
    void viewIsScopedToTheSessionForBothRolesIncludingHistory() throws Exception {
        long outsider = account("customer");
        db.sql("UPDATE quotes SET customer_id = ? WHERE contractor_id = ? AND customer_id = ?")
                .params(outsider, other, customer).update();
        db.sql("UPDATE quotes SET start_date = DATE '2026-11-10' WHERE id = ?").param(assigned).update();
        db.sql("""
                INSERT INTO job_status_updates (quote_id, status, note)
                SELECT id, 'on_hold', 'Private note' FROM quotes
                WHERE (customer_id = ? AND contractor_id = ?) OR id = ?
                """).params(outsider, other, pending).update();

        String url = "/api/job-status/view";
        mvc.perform(get(url).param("userId", Long.toString(customer))).andExpect(status().isUnauthorized());
        mvc.perform(get(url).session(session(-1))).andExpect(status().isUnauthorized());
        mvc.perform(get(url).session(session(account("other")))).andExpect(status().isForbidden());
        mvc.perform(get(url).session(session(customer)))
                .andExpect(jsonPath("$.jobs[0].status").value("scheduled"))
                .andExpect(jsonPath("$.jobs[0].history").isEmpty());

        for (String next : new String[]{"in_progress", "on_hold"}) {
            mvc.perform(update(assigned, "{\"status\":\"" + next + "\",\"note\":\"Waiting for parts\"}")
                    .session(session(contractor))).andExpect(status().isOk());
        }
        for (long viewer : new long[]{customer, contractor}) {
            mvc.perform(get(url).session(session(viewer)).param("customerId", Long.toString(outsider))
                            .param("contractorId", Long.toString(other)).param("role", "contractor"))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.user.id").value(viewer))
                    .andExpect(jsonPath("$.jobs.length()").value(1))
                    .andExpect(jsonPath("$.jobs[0].id").value(assigned))
                    .andExpect(jsonPath("$.jobs[0].title").value("Repair"))
                    .andExpect(jsonPath("$.jobs[0].scheduledDate").value("2026-11-10"))
                    .andExpect(jsonPath("$.jobs[0].customerUsername").value(users.findById(customer).orElseThrow().getUsername()))
                    .andExpect(jsonPath("$.jobs[0].contractorUsername").value(users.findById(contractor).orElseThrow().getUsername()))
                    .andExpect(jsonPath("$.jobs[0].status").value("on_hold"))
                    .andExpect(jsonPath("$.jobs[0].history.length()").value(2))
                    .andExpect(jsonPath("$.jobs[0].history[0].status").value("on_hold"))
                    .andExpect(jsonPath("$.jobs[0].history[0].note").value("Waiting for parts"))
                    .andExpect(jsonPath("$.jobs[0].history[0].at").isNotEmpty())
                    .andExpect(jsonPath("$.jobs[0].history[1].status").value("in_progress"));
        }
        mvc.perform(get(url).session(session(account("customer"))).param("userId", Long.toString(customer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.jobs").isEmpty());
    }

    @Test
    void rejectsInvalidInputWithoutWriting() throws Exception {
        for (String json : new String[]{"{", "{}", "{\"status\":\"accepted\"}", "{\"status\":\"on_hold\",\"note\":\" \"}",
                "{\"status\":\"completed\",\"note\":\"" + "x".repeat(301) + "\"}"}) {
            mvc.perform(update(assigned, json).session(session(contractor))).andExpect(status().isBadRequest());
        }
        assertEquals(0, countUpdates());
    }

    @Test
    void contractorCannotCreateAssignmentByImpersonatingCustomer() throws Exception {
        String url = "/api/quotes/" + pending + "/accept";
        mvc.perform(post(url).header("X-Requested-With", "TradeMon").contentType("application/json")
                .content("{\"customerId\":" + customer + "}").session(session(contractor))).andExpect(status().isBadRequest());
        mvc.perform(post(url).header("X-Requested-With", "TradeMon").contentType("application/json")
                .content("{}").session(session(customer))).andExpect(status().isOk());
        // The test spans both requests in one transaction. Flush the JPA acceptance before the JDBC read.
        entityManager.flush();
        assertTrue(jobs.list(contractor).stream().anyMatch(job -> job.id() == pending));
    }
}
