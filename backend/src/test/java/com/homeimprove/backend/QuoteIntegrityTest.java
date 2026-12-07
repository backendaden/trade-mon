package com.homeimprove.backend;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.service.QuoteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

// Explicit opt-in: run only with a disposable database and overridden datasource settings.
@EnabledIfEnvironmentVariable(named = "TRADEMON_DISPOSABLE_DB", matches = "true")
@SpringBootTest(properties = {
    "spring.datasource.url=${TRADEMON_TEST_DB_URL}",
    "spring.datasource.username=${TRADEMON_TEST_DB_USER:postgres}",
    "spring.datasource.password=${TRADEMON_TEST_DB_PASSWORD:}",
    "spring.jpa.hibernate.ddl-auto=none"
})
@org.junit.jupiter.api.Tag("contractor-bids")
@org.junit.jupiter.api.Tag("quote-comparison")
class QuoteIntegrityTest {
    @Autowired QuoteService service;
    @Autowired JdbcClient db;
    long customer, contractor, other, project;

    long account(String role) {
        return db.sql("INSERT INTO users(username,password,role) VALUES (?, 'test', ?) RETURNING id")
                .params(UUID.randomUUID().toString(), role).query(Long.class).single();
    }
    @BeforeEach void setup() {
        customer = account("customer"); contractor = account("contractor"); other = account("contractor");
        project = db.sql("INSERT INTO project_requests(customer_id,trade,description,location) VALUES (?, 'Plumbing','Work','16057') RETURNING id")
                .param(customer).query(Long.class).single();
    }
    QuoteRequest request(long owner) {
        QuoteRequest r = new QuoteRequest(); r.setContractorId(owner); r.setProjectRequestId(project);
        r.setJobTitle("Plumbing"); r.setDescription("Repair"); r.setPrice(new BigDecimal("100.00"));
        r.setEstimatedDays(1); r.setStartDate(LocalDate.now().plusDays(10)); return r;
    }
    long quote(long owner, String status) {
        return db.sql("INSERT INTO quotes(contractor_id,customer_id,project_request_id,job_title,description,price,estimated_days,status) VALUES (?,?,?,'Work','Repair',100,1,?) RETURNING id")
                .params(owner,customer,project,status).query(Long.class).single();
    }
    String status(long id) {
        return db.sql("SELECT status FROM quotes WHERE id=?").param(id).query(String.class).single();
    }
    long count(String status) {
        return db.sql("SELECT count(*) FROM quotes WHERE project_request_id=? AND status=?")
                .params(project,status).query(Long.class).single();
    }
    @Test void acceptanceAwardsProjectAndDeclinesOnlyCompetitors() {
        long a=quote(contractor,"sent"), b=quote(other,"sent");
        service.accept(a,customer);
        assertEquals("accepted",status(a)); assertEquals("declined",status(b));
        assertEquals("awarded",db.sql("SELECT status FROM project_requests WHERE id=?").param(project).query(String.class).single());
        assertThrows(IllegalArgumentException.class,()->service.accept(b,customer));
        assertEquals("accepted",status(a));
    }
    @Test void declinedQuoteCannotBeAcceptedEvenOnOpenProject() {
        long q=quote(contractor,"declined");
        assertThrows(IllegalArgumentException.class,()->service.accept(q,customer));
        assertEquals("declined",status(q));
    }
    @Test void existingWinnerBlocksAcceptanceEvenWhenProjectIncorrectlyOpen() {
        long a=quote(contractor,"accepted"), b=quote(other,"sent");
        assertThrows(IllegalArgumentException.class,()->service.accept(b,customer));
        assertEquals("accepted",status(a)); assertEquals("sent",status(b));
    }
    @Test void failedProjectAwardRollsBackAllQuoteChanges() {
        long a=quote(contractor,"sent"), b=quote(other,"sent");
        db.sql("ALTER TABLE project_requests ADD CONSTRAINT test_award_"+project+
                " CHECK (id <> "+project+" OR status <> 'awarded')").update();
        assertThrows(RuntimeException.class,()->service.accept(a,customer));
        assertEquals("sent",status(a)); assertEquals("sent",status(b));
        assertEquals("open",db.sql("SELECT status FROM project_requests WHERE id=?").param(project).query(String.class).single());
    }
    // Separate threads call the real Spring proxy and commit independent transactions.
    List<Boolean> race(Runnable first, Runnable second) throws Exception {
        CountDownLatch ready=new CountDownLatch(2), start=new CountDownLatch(1);
        try (ExecutorService pool=Executors.newFixedThreadPool(2)) {
            var tasks=List.of(first,second).stream().map(action->pool.submit(()->{
                ready.countDown(); if(!start.await(10,TimeUnit.SECONDS)) throw new AssertionError("Timed out");
                try { action.run(); return true; } catch(IllegalArgumentException expected) { return false; }
            })).toList();
            assertTrue(ready.await(10,TimeUnit.SECONDS)); start.countDown();
            return List.of(tasks.get(0).get(20,TimeUnit.SECONDS),tasks.get(1).get(20,TimeUnit.SECONDS));
        }
    }
    @Test void simultaneousDuplicateSubmissionsSaveOneQuote() throws Exception {
        assertEquals(1,race(()->service.submit(request(contractor)),()->service.submit(request(contractor)))
                .stream().filter(Boolean::booleanValue).count());
        assertEquals(1,count("sent"));
    }
    @Test void simultaneousAcceptancesKeepOneWinner() throws Exception {
        long a=quote(contractor,"sent"),b=quote(other,"sent");
        assertEquals(1,race(()->service.accept(a,customer),()->service.accept(b,customer))
                .stream().filter(Boolean::booleanValue).count());
        assertEquals(1,count("accepted")); assertEquals(1,count("declined"));
    }
    @Test void submissionRacingAcceptanceCannotLeaveOpenCompetitor() throws Exception {
        long a=quote(contractor,"sent");
        race(()->service.submit(request(other)),()->service.accept(a,customer));
        assertEquals("accepted",status(a)); assertEquals(0,count("sent"));
    }
    @Test void editingRacingAcceptanceCannotRestoreSentStatus() throws Exception {
        long a=quote(contractor,"sent");
        race(()->service.update(a,request(contractor)),()->service.accept(a,customer));
        assertEquals("accepted",status(a));
    }
    @Test void databaseRejectsDuplicatePairAndSecondWinner() {
        quote(contractor,"accepted");
        assertThrows(RuntimeException.class,()->quote(contractor,"sent"));
        assertThrows(RuntimeException.class,()->quote(other,"accepted"));
        assertEquals(1,count("accepted")); assertEquals(0,count("sent"));
    }
    @Test void directQuotesRemainIndependentAndDeclinedDirectQuoteIsRejected() {
        long a=quote(contractor,"sent"),b=quote(other,"declined");
        db.sql("UPDATE quotes SET project_request_id=NULL WHERE id IN (?,?)").params(a,b).update();
        service.accept(a,customer);
        assertEquals("accepted",status(a));
        assertThrows(IllegalArgumentException.class,()->service.accept(b,customer));
        assertEquals("declined",status(b));
    }
}
