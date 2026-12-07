package com.homeimprove.backend;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.service.RatingService;
import com.homeimprove.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.dao.DataIntegrityViolationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "TRADEMON_DISPOSABLE_DB", matches = "true")
@SpringBootTest(properties = {
    "spring.datasource.url=${TRADEMON_TEST_DB_URL}",
    "spring.datasource.username=${TRADEMON_TEST_DB_USER:postgres}",
    "spring.datasource.password=${TRADEMON_TEST_DB_PASSWORD:}",
    "spring.jpa.hibernate.ddl-auto=none"
})
@org.junit.jupiter.api.Tag("project-requests")
@org.junit.jupiter.api.Tag("contractor-bids")
class V4RecordIntegrityTest {
    @Autowired JdbcClient db;
    @Autowired RatingService ratings;
    @Autowired ContractRepository contracts;
    @Autowired MaterialEstimateRepository estimates;
    @Autowired FavoriteRepository favorites;
    long customer, contractor, otherCustomer, otherContractor, project, quote;
    long user(String role) {
        return db.sql("INSERT INTO users(username,password,role) VALUES (?, 'test', ?) RETURNING id")
            .params(UUID.randomUUID().toString(),role).query(Long.class).single();
    }
    @BeforeEach void setup() {
        customer=user("customer"); contractor=user("contractor");
        otherCustomer=user("customer"); otherContractor=user("contractor");
        project=db.sql("INSERT INTO project_requests(customer_id,trade,description,location) VALUES (?, 'Plumbing','Work','16057') RETURNING id")
            .param(customer).query(Long.class).single();
        quote=db.sql("INSERT INTO quotes(customer_id,contractor_id,project_request_id,job_title,description,price,estimated_days) VALUES (?,?,?,'Work','Repair',100,1) RETURNING id")
            .params(customer,contractor,project).query(Long.class).single();
    }
    @Test void statusesAndHoursRejectInvalidValuesAndAllowNullLegacyHours() {
        assertThrows(DataIntegrityViolationException.class,()->db.sql("UPDATE project_requests SET status='wrong' WHERE id=?").param(project).update());
        assertThrows(DataIntegrityViolationException.class,()->db.sql("UPDATE quotes SET status='wrong' WHERE id=?").param(quote).update());
        for(int value:new int[]{0,-1,2001})
            assertThrows(DataIntegrityViolationException.class,()->db.sql("UPDATE quotes SET hours=? WHERE id=?").params(value,quote).update());
        for(int value:new int[]{1,2000}) db.sql("UPDATE quotes SET hours=? WHERE id=?").params(value,quote).update();
        db.sql("UPDATE quotes SET hours=NULL WHERE id=?").param(quote).update();
    }
    @Test void projectOwnershipCannotDriftInEitherDirection() {
        assertThrows(DataIntegrityViolationException.class,()->db.sql("UPDATE quotes SET customer_id=? WHERE id=?").params(otherCustomer,quote).update());
        assertThrows(DataIntegrityViolationException.class,()->db.sql("UPDATE project_requests SET customer_id=? WHERE id=?").params(otherCustomer,project).update());
    }
    Contract contract() {
        Contract c=new Contract(); c.setCustomerId(customer);c.setContractorId(contractor);c.setQuoteId(quote);
        c.setProjectName("Project");c.setCustomerName("Customer");c.setContractorName("Contractor");
        c.setDescription("d".repeat(2000));c.setTerms("t".repeat(4000));c.setCost(new BigDecimal("123.45"));
        c.setStartDate(LocalDate.of(2035,1,1));c.setEndDate(LocalDate.of(2035,1,2));return c;
    }
    @Test void contractPartiesMatchAndQuoteDeletionPreservesContractParties() {
        Contract c=contracts.saveAndFlush(contract());
        assertEquals(new BigDecimal("123.45"),contracts.findById(c.getId()).orElseThrow().getCost());
        assertThrows(DataIntegrityViolationException.class,()->db.sql("UPDATE contracts SET contractor_id=? WHERE id=?").params(otherContractor,c.getId()).update());
        assertThrows(DataIntegrityViolationException.class,()->db.sql("UPDATE quotes SET contractor_id=? WHERE id=?").params(otherContractor,quote).update());
        // Disposable database only: verify the existing SET NULL policy still preserves contract parties.
        db.sql("DELETE FROM quotes WHERE id=?").param(quote).update();
        Contract saved=contracts.findById(c.getId()).orElseThrow();
        assertNull(saved.getQuoteId()); assertEquals(customer,saved.getCustomerId()); assertEquals(contractor,saved.getContractorId());
    }
    @Test void schedulePartiesCannotDifferFromQuote() {
        String insert="INSERT INTO scheduled_jobs(quote_id,customer_id,contractor_id,scheduled_date,duration_days,start_time,end_time) VALUES (?,?,?,'2035-01-01',1,'09:00','10:00')";
        assertThrows(DataIntegrityViolationException.class,()->db.sql(insert).params(quote,otherCustomer,contractor).update());
        assertThrows(DataIntegrityViolationException.class,()->db.sql(insert).params(quote,customer,otherContractor).update());
        db.sql(insert).params(quote,customer,contractor).update();
        assertThrows(DataIntegrityViolationException.class,()->db.sql("UPDATE quotes SET contractor_id=? WHERE id=?").params(otherContractor,quote).update());
    }
    @Test void concurrentRatingsUpdateOneRecord() throws Exception {
        // Ratings require a completed accepted job; this fixture previously had only a sent quote.
        db.sql("UPDATE quotes SET status='accepted' WHERE id=?").param(quote).update();
        db.sql("INSERT INTO job_status_updates(quote_id,status,note) VALUES (?,'completed','Finished')").param(quote).update();
        CountDownLatch ready=new CountDownLatch(2),start=new CountDownLatch(1);
        try(ExecutorService pool=Executors.newFixedThreadPool(2)) {
            Callable<Long> task=()-> { ready.countDown();assertTrue(start.await(10,TimeUnit.SECONDS));return ratings.submit(customer,contractor,4,"Good").getId(); };
            Future<Long> a=pool.submit(task), b=pool.submit(task);
            assertTrue(ready.await(10,TimeUnit.SECONDS));start.countDown();
            assertEquals(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
        }
        assertEquals(1L,db.sql("SELECT count(*) FROM ratings WHERE customer_id=? AND contractor_id=?").params(customer,contractor).query(Long.class).single());
        assertThrows(DataIntegrityViolationException.class,()->db.sql("INSERT INTO ratings(customer_id,contractor_id,stars) VALUES (?,?,5)").params(customer,contractor).update());
    }
    @Test void estimateAndFavoriteMappingsRoundTrip() {
        MaterialEstimate e=new MaterialEstimate();e.setContractorId(contractor);e.setProjectRequestId(project);e.setTotalCost(new BigDecimal("12.50"));
        e.getMaterials().add(new MaterialEstimateItem("Pipe",new BigDecimal("2.500"),new BigDecimal("5.00"),"d".repeat(1000)));
        MaterialEstimate saved=estimates.saveAndFlush(e);
        assertEquals(new BigDecimal("12.50"),estimates.findById(saved.getId()).orElseThrow().getTotalCost());
        assertEquals(new BigDecimal("2.500"),db.sql("SELECT quantity FROM material_estimate_items WHERE estimate_id=?").param(saved.getId()).query(BigDecimal.class).single());
        Favorite f=new Favorite();f.setCustomerId(customer);f.setContractorId(contractor);
        Favorite stored=favorites.saveAndFlush(f);assertEquals(contractor,favorites.findById(stored.getId()).orElseThrow().getContractorId());
    }
}
