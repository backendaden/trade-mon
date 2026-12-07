package com.homeimprove.backend;

import com.homeimprove.backend.controller.ScheduledJobController;
import com.homeimprove.backend.controller.ContractorScheduleController;
import com.homeimprove.backend.controller.UserController;
import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real PostgreSQL tests. Use a disposable database initialized with database/schema.sql. */
@SpringBootTest
@Transactional
@org.junit.jupiter.api.Tag("availability-calendar")
class ScheduledJobTest {
    @Autowired ScheduledJobService service;
    @Autowired ContractorScheduleService availability;
    @Autowired JobStatusService statuses;
    @Autowired UserRepository users;
    @Autowired JdbcClient db;
    @Autowired UserController login;
    private MockMvc mvc;
    private long owner, customer, other, stranger, first, second;
    private static final LocalDate DAY = LocalDate.of(2035, 1, 8); // Monday
    private static final String BASE = "/api/scheduled-jobs";

    private long account(String role) {
        User u = new User(); u.setUsername(UUID.randomUUID().toString());
        u.setPassword("testpass"); u.setRole(role); return users.saveAndFlush(u).getId();
    }
    private long quote(long contractor, long client, String status) {
        return db.sql("""
            INSERT INTO quotes (contractor_id, customer_id, job_title, description, price, estimated_days, status)
            VALUES (?, ?, ?, 'Work', 100, 1, ?) RETURNING id
            """).params(contractor, client, "Project " + UUID.randomUUID(), status).query(Long.class).single();
    }
    @BeforeEach void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new ScheduledJobController(service),
            new ContractorScheduleController(availability), login).build();
        owner = account("contractor"); customer = account("customer");
        other = account("contractor"); stranger = account("customer");
        first = quote(owner, customer, "accepted"); second = quote(owner, customer, "accepted");
        for (String day : List.of("mon", "tue", "wed", "thu", "fri", "sat", "sun")) {
            availability.createAvailability(owner, new ContractorAvailabilityRequest(day, true,
                LocalTime.of(8, 0), LocalTime.of(17, 0)));
        }
    }
    private ScheduleJobRequest request(LocalDate date, String start, String end, int days, long version) {
        return new ScheduleJobRequest(date, LocalTime.parse(start), LocalTime.parse(end), days, version);
    }
    private ScheduledJob save(long quote, LocalDate date, String start, String end, int days, long version) {
        return service.save(owner, quote, request(date, start, end, days, version));
    }
    private MockHttpServletRequestBuilder as(long id, MockHttpServletRequestBuilder request) {
        var session = new MockHttpSession(); session.setAttribute("userId", id);
        return request.session(session).header("X-Requested-With", "TradeMon").contentType("application/json");
    }
    private String body(long version) {
        return """
            {"scheduledDate":"2035-01-08","startTime":"09:00","endTime":"12:00","durationDays":1,"version":%d}
            """.formatted(version);
    }
    @Test void cancellationRetainsRecordsReleasesTimeAndCanBeScheduledAgain() throws Exception {
        db.sql("""
            INSERT INTO contracts (quote_id, contractor_id, customer_id, project_name, contractor_name,
                customer_name, description, cost, start_date, end_date, terms, status)
            VALUES (?, ?, ?, 'Repair', 'Contractor', 'Customer', 'Work', 100, ?, ?, 'Agreed', 'signed')
            """).params(first,owner,customer,DAY,DAY).update();
        String contractBefore=db.sql("SELECT row_to_json(c)::text FROM contracts c WHERE quote_id = ?")
            .param(first).query(String.class).single();
        var scheduled=save(first, DAY, "09:00", "12:00", 1, 0);
        mvc.perform(as(other, post(BASE + "/" + first + "/cancel-schedule")).content("{\"version\":1}"))
            .andExpect(status().isNotFound());
        mvc.perform(post(BASE + "/" + first + "/cancel-schedule").contentType("application/json").content("{\"version\":1}"))
            .andExpect(status().isForbidden());
        mvc.perform(as(customer, post(BASE + "/" + first + "/cancel-schedule")).content("{\"version\":1}"))
            .andExpect(status().isForbidden());
        mvc.perform(as(owner, post(BASE + "/" + first + "/cancel-schedule")).content("{\"version\":1}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        var canceled=service.list(owner).stream().filter(j->j.id()==first).findFirst().orElseThrow();
        // Existing clients retain the same behavior through the previous endpoint alias.
        mvc.perform(as(owner, post(BASE + "/" + first + "/cancel")).content("{\"version\":2}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        assertNull(canceled.scheduledDate()); assertEquals(scheduled.status(),canceled.status());
        assertEquals("accepted",db.sql("SELECT status FROM quotes WHERE id = ?").param(first).query(String.class).single());
        assertEquals(1L,db.sql("SELECT count(*) FROM scheduled_jobs WHERE quote_id = ? AND cancelled").param(first).query(Long.class).single());
        assertEquals(2L,db.sql("SELECT count(*) FROM job_status_updates WHERE quote_id = ?").param(first).query(Long.class).single());
        assertEquals(contractBefore,db.sql("SELECT row_to_json(c)::text FROM contracts c WHERE quote_id = ?")
            .param(first).query(String.class).single());
        save(second, DAY, "09:00", "12:00", 1, 0); // Released the reservation.
        assertThrows(ResponseStatusException.class,()->service.cancelScheduledJob(owner, first, 1L));
        assertThrows(ResponseStatusException.class,()->save(first, DAY.plusDays(1), "09:00", "12:00", 1, 1));
        var again=save(first, DAY.plusDays(1), "09:00", "12:00", 1, canceled.version());
        assertEquals(3,again.version()); assertEquals(DAY.plusDays(1),again.scheduledDate());
        statuses.update(owner,first,new JobStatusService.Change("completed","Done"));
        assertThrows(ResponseStatusException.class,()->service.cancelScheduledJob(owner,first,again.version()));
    }
    @Test void headerlessLoginCannotInvalidateAnExistingSession() throws Exception {
        var session=new MockHttpSession(); session.setAttribute("userId",owner);
        mvc.perform(post("/api/users/login").session(session).contentType("application/json")
            .content("{\"login\":\"nonexistent\",\"password\":\"wrong\"}"))
            .andExpect(status().isUnauthorized());
        assertFalse(session.isInvalid()); assertEquals(owner,session.getAttribute("userId"));
    }
    @Test void availabilityChangesReportEveryAffectedProjectAndPreserveAllRecords() throws Exception {
        var a = save(first, DAY, "09:00", "12:00", 3, 0);
        var b = save(second, DAY, "13:00", "16:00", 3, 0);
        String before = db.sql("SELECT json_agg(s ORDER BY quote_id)::text FROM scheduled_jobs s WHERE contractor_id = ?")
            .param(owner).query(String.class).single();
        String history = db.sql("SELECT json_agg(h ORDER BY id)::text FROM job_status_updates h WHERE quote_id IN (?, ?)")
            .params(first, second).query(String.class).single();
        for (String change : List.of("{\"isAvailable\":false}",
                "{\"isAvailable\":true,\"startTime\":\"10:00\",\"endTime\":\"15:00\"}")) {
            mvc.perform(as(owner, put("/api/contractor-schedule/availability/tue")).content(change))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString(a.title())))
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString(b.title())));
        }
        mvc.perform(as(owner, delete("/api/contractor-schedule/availability/tue")))
            .andExpect(status().isConflict());
        var slot = availability.getAvailability(owner, "tue");
        assertTrue(slot.isAvailable()); assertEquals(LocalTime.of(8, 0), slot.startTime());
        assertEquals(LocalTime.of(17, 0), slot.endTime());
        assertEquals(before, db.sql("SELECT json_agg(s ORDER BY quote_id)::text FROM scheduled_jobs s WHERE contractor_id = ?")
            .param(owner).query(String.class).single());
        assertEquals(history, db.sql("SELECT json_agg(h ORDER BY id)::text FROM job_status_updates h WHERE quote_id IN (?, ?)")
            .params(first, second).query(String.class).single());
    }

    @Test void daysOffAndVacationMovesCheckAllJobsAndEveryDate() throws Exception {
        var a = save(first, DAY, "09:00", "12:00", 3, 0);
        var b = save(second, DAY, "13:00", "16:00", 3, 0);
        for (int i = 0; i < 3; i++) {
            mvc.perform(as(owner, post("/api/contractor-schedule/time-off"))
                .content("{\"offDate\":\"" + DAY.plusDays(i) + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString(a.title())))
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString(b.title())));
        }
        assertTrue(availability.listTimeOff(owner).isEmpty());
        LocalDate free = DAY.plusDays(3);
        availability.createTimeOff(owner, new ContractorTimeOffRequest(free));
        mvc.perform(as(owner, put("/api/contractor-schedule/time-off/" + free))
            .content("{\"offDate\":\"" + DAY.plusDays(1) + "\"}"))
            .andExpect(status().isConflict());
        assertEquals(List.of(new ContractorTimeOff(owner, free)), availability.listTimeOff(owner));
        availability.deleteTimeOff(owner, free);
        assertTrue(availability.listTimeOff(owner).isEmpty());
    }

    @Test void compatibleEditsRemainAllowedAndOtherContractorsAreIsolated() {
        save(first, DAY, "09:00", "12:00", 1, 0);
        save(second, DAY, "13:00", "16:00", 1, 0);
        availability.updateAvailability(owner, "mon", new ContractorAvailabilityRequest("mon", true,
            LocalTime.of(9, 0), LocalTime.of(16, 0)));
        availability.updateAvailability(owner, "tue", new ContractorAvailabilityRequest("tue", false, null, null));
        availability.deleteAvailability(owner, "wed");
        availability.createTimeOff(owner, new ContractorTimeOffRequest(DAY.minusDays(1)));
        availability.createTimeOff(owner, new ContractorTimeOffRequest(DAY.plusDays(1)));
        availability.createTimeOff(other, new ContractorTimeOffRequest(DAY));
        availability.createAvailability(other, new ContractorAvailabilityRequest("mon", false, null, null));
        assertEquals(2, service.list(owner).stream().filter(j -> j.version() > 0).count());
    }

    @Test void savedReservationsRemainProtectedRegardlessOfStatusAndMissingAvailability() {
        save(first, DAY, "09:00", "12:00", 8, 0); // includes the following Monday
        statuses.update(owner, first, new JobStatusService.Change("completed", "Finished"));
        // Legacy/inconsistent data must still be protected when recreating availability.
        db.sql("DELETE FROM contractor_availability WHERE contractor_id = ? AND day_of_week = 'mon'").param(owner).update();
        assertThrows(ResponseStatusException.class, () -> availability.createAvailability(owner,
            new ContractorAvailabilityRequest("mon", false, null, null)));
        assertThrows(ResponseStatusException.class, () -> availability.createTimeOff(owner,
            new ContractorTimeOffRequest(DAY.plusDays(7))));
        availability.createAvailability(owner, new ContractorAvailabilityRequest("mon", true,
            LocalTime.of(9, 0), LocalTime.of(12, 0)));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void simultaneousSchedulingAndAvailabilityChangeCannotBothCommit(boolean dayOff) throws Exception {
        var ready = new CountDownLatch(2); var go = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Integer> scheduling = () -> {
                ready.countDown(); assertTrue(go.await(10, TimeUnit.SECONDS));
                try { save(first, DAY, "09:00", "12:00", 1, 0); return 200; }
                catch (ResponseStatusException e) { return e.getStatusCode().value(); }
            };
            Callable<Integer> edit = () -> {
                ready.countDown(); assertTrue(go.await(10, TimeUnit.SECONDS));
                try {
                    if (dayOff) availability.createTimeOff(owner, new ContractorTimeOffRequest(DAY));
                    else availability.updateAvailability(owner, "mon", new ContractorAvailabilityRequest("mon", true,
                        LocalTime.of(13, 0), LocalTime.of(17, 0)));
                    return 200;
                } catch (ResponseStatusException e) { return e.getStatusCode().value(); }
            };
            var schedulingResult = pool.submit(scheduling); var editResult = pool.submit(edit);
            assertTrue(ready.await(10, TimeUnit.SECONDS)); go.countDown();
            var outcomes = List.of(schedulingResult.get(20, TimeUnit.SECONDS), editResult.get(20, TimeUnit.SECONDS));
            assertEquals(List.of(200, 409), outcomes.stream().sorted().toList());
            boolean scheduled = service.list(owner).stream().anyMatch(j -> j.version() > 0);
            if (dayOff) assertEquals(!scheduled, !availability.listTimeOff(owner).isEmpty());
            else assertEquals(scheduled ? LocalTime.of(8, 0) : LocalTime.of(13, 0),
                availability.getAvailability(owner, "mon").startTime());
        } finally {
            db.sql("DELETE FROM scheduled_jobs WHERE contractor_id = ?").param(owner).update();
            for (long id : List.of(owner, customer, other, stranger)) users.deleteById(id);
        }
    }
    @Test void multipleProjectsDifferentDaysAndAdjacentHoursPersist() throws Exception {
        save(first, DAY, "09:00", "12:00", 1, 0);
        save(second, DAY, "12:00", "17:00", 1, 0);
        long third = quote(owner, customer, "accepted");
        save(third, DAY.plusDays(1), "09:00", "12:00", 1, 0);
        assertEquals(3, db.sql("SELECT count(*) FROM scheduled_jobs WHERE contractor_id = ?").param(owner).query(Integer.class).single());
        mvc.perform(as(customer, get(BASE))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
            .andExpect(jsonPath("$[0].durationMinutes").value(180)).andExpect(jsonPath("$[0].endTime").value("12:00:00"))
            .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(as(stranger, get(BASE))).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(as(other, get(BASE))).andExpect(jsonPath("$.length()").value(0));
    }
    @Test void overlappingHoursRejectWithoutWriting() {
        save(first, DAY, "09:00", "12:00", 1, 0);
        var error = assertThrows(ResponseStatusException.class, () -> save(second, DAY, "11:59", "13:00", 1, 0));
        assertEquals(409, error.getStatusCode().value()); assertTrue(error.getReason().contains("overlap"));
        assertEquals(0, service.list(owner).stream().filter(j -> j.id() == second).findFirst().orElseThrow().version());
    }
    @Test void outsideWorkingHoursAndMissingWeekdayReject() {
        assertThrows(ResponseStatusException.class, () -> save(first, DAY, "07:59", "10:00", 1, 0));
        assertThrows(ResponseStatusException.class, () -> save(first, DAY, "16:00", "17:01", 1, 0));
        availability.deleteAvailability(owner, "mon");
        assertThrows(ResponseStatusException.class, () -> save(first, DAY, "09:00", "12:00", 1, 0));
    }
    @Test void dayOffVacationAndEveryDayOfMultidayWindowAreChecked() {
        availability.createTimeOff(owner, new ContractorTimeOffRequest(DAY.plusDays(1)));
        assertThrows(ResponseStatusException.class, () -> save(first, DAY, "09:00", "12:00", 2, 0));
        availability.deleteTimeOff(owner, DAY.plusDays(1));
        availability.updateAvailability(owner, "tue", new ContractorAvailabilityRequest("tue", true, LocalTime.of(10, 0), LocalTime.of(17, 0)));
        assertThrows(ResponseStatusException.class, () -> save(first, DAY, "09:00", "12:00", 2, 0));
        save(second, DAY.plusDays(1), "11:00", "13:00", 1, 0);
        assertThrows(ResponseStatusException.class, () -> save(first, DAY, "10:00", "12:00", 2, 0));
        var saved = save(first, DAY, "13:00", "15:00", 2, 0);
        assertEquals(DAY.plusDays(1), saved.endDate()); assertEquals(240, saved.durationMinutes());
    }
    @Test void rescheduleIsAtomicIdempotentVersionedAndPreservesStatusHistory() {
        statuses.update(owner, first, new JobStatusService.Change("on_hold", "Waiting for parts"));
        var saved = save(first, DAY, "09:00", "12:00", 1, 0);
        save(first, DAY, "09:00", "12:00", 1, 0); // lost response retry
        assertEquals(2, db.sql("SELECT count(*) FROM job_status_updates WHERE quote_id = ?").param(first).query(Integer.class).single());
        assertEquals("on_hold", saved.status());
        save(second, DAY.plusDays(1), "09:00", "12:00", 1, 0);
        assertThrows(ResponseStatusException.class, () -> save(first, DAY.plusDays(1), "09:00", "12:00", 1, 1));
        assertEquals(DAY, service.list(owner).stream().filter(j -> j.id() == first).findFirst().orElseThrow().scheduledDate());
        var moved = save(first, DAY.plusDays(2), "10:00", "14:00", 1, 1);
        assertEquals(2, moved.version());
        assertThrows(ResponseStatusException.class, () -> save(first, DAY.plusDays(3), "10:00", "14:00", 1, 1));
        assertEquals(DAY.plusDays(2), statuses.list(owner).stream().filter(j -> j.id() == first).findFirst().orElseThrow().scheduledDate());
        assertEquals(1, db.sql("SELECT count(*) FROM scheduled_jobs WHERE quote_id = ?").param(first).query(Integer.class).single());
    }
    @Test void sessionOwnershipRoleHeaderAndAcceptedQuoteAreRequired() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mvc.perform(put(BASE + "/" + first).header("X-Requested-With", "TradeMon").contentType("application/json").content(body(0)))
            .andExpect(status().isUnauthorized());
        mvc.perform(as(customer, put(BASE + "/" + first)).content(body(0))).andExpect(status().isForbidden());
        mvc.perform(as(other, put(BASE + "/" + first)).content(body(0))).andExpect(status().isNotFound());
        long sent = quote(owner, customer, "sent");
        mvc.perform(as(owner, put(BASE + "/" + sent)).content(body(0))).andExpect(status().isNotFound());
        mvc.perform(as(owner, get(BASE)).param("contractorId", "1")).andExpect(status().isBadRequest());
        var session = new MockHttpSession(); session.setAttribute("userId", owner);
        mvc.perform(put(BASE + "/" + first).session(session).contentType("application/json").content(body(0))).andExpect(status().isForbidden());
        mvc.perform(options(BASE + "/" + first).header("Origin", "https://untrusted.example")
            .header("Access-Control-Request-Method", "PUT").header("Access-Control-Request-Headers", "X-Requested-With"))
            .andExpect(status().isForbidden());
        mvc.perform(as(owner, put(BASE + "/" + first)).content(body(0).replace("\"version\":0", "\"version\":0,\"contractorId\":" + other + ",\"customerId\":" + stranger)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contractorId").value(owner)).andExpect(jsonPath("$.customerId").value(customer));
    }
    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "{bad",
        "{\"scheduledDate\":\"2035-02-30\"}",
        "{\"scheduledDate\":\"2035-01-08\",\"startTime\":\"12:00\",\"endTime\":\"09:00\",\"durationDays\":1,\"version\":0}",
        "{\"scheduledDate\":\"2035-01-08\",\"startTime\":\"09:00:01\",\"endTime\":\"12:00\",\"durationDays\":1,\"version\":0}",
        "{\"scheduledDate\":\"2035-01-08\",\"startTime\":\"09:00\",\"endTime\":\"12:00\",\"durationDays\":366,\"version\":0}",
        "{\"scheduledDate\":\"2035-01-08\",\"startTime\":\"09:00\",\"endTime\":\"12:00\",\"durationDays\":1}",
        "{\"scheduledDate\":\"2000-01-01\",\"startTime\":\"09:00\",\"endTime\":\"12:00\",\"durationDays\":1,\"version\":0}"})
    void invalidDataDoesNotWrite(String body) throws Exception {
        mvc.perform(as(owner, put(BASE + "/" + first)).content(body)).andExpect(status().isBadRequest());
        assertEquals(0, db.sql("SELECT count(*) FROM scheduled_jobs WHERE contractor_id = ?").param(owner).query(Integer.class).single());
    }
    @Test void logoutAndLoginWithFreshSessionsRetainsSchedules() throws Exception {
        String username = users.findById(owner).orElseThrow().getUsername();
        var result = mvc.perform(post("/api/users/login").header("X-Requested-With", "TradeMon").contentType("application/json")
            .content("{\"login\":\"" + username + "\",\"password\":\"testpass\"}"))
            .andExpect(status().isOk()).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(put(BASE + "/" + first).session(session).header("X-Requested-With", "TradeMon")
            .contentType("application/json").content(body(0))).andExpect(status().isOk());
        mvc.perform(post("/api/users/logout").session(session).header("X-Requested-With", "TradeMon")).andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        var again = mvc.perform(post("/api/users/login").header("X-Requested-With", "TradeMon").contentType("application/json")
            .content("{\"login\":\"" + username + "\",\"password\":\"testpass\"}"))
            .andExpect(status().isOk()).andReturn();
        mvc.perform(get(BASE).session((MockHttpSession) again.getRequest().getSession(false)))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].scheduledDate").value("2035-01-08"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void simultaneousConflictingOrDuplicateRequestsCommitExactlyOneSchedule(boolean duplicate) throws Exception {
        // Fixtures and service calls commit on separate connections; not wrapped in a test transaction.
        var ready = new CountDownLatch(2); var go = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var tasks = List.of(first, duplicate ? first : second).stream().map(id -> pool.submit(() -> {
                ready.countDown(); assertTrue(go.await(10, TimeUnit.SECONDS));
                try { save(id, DAY, "09:00", "12:00", 1, 0); return 200; }
                catch (ResponseStatusException e) { return e.getStatusCode().value(); }
            })).toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS)); go.countDown();
            assertEquals(duplicate ? List.of(200, 200) : List.of(200, 409), tasks.stream().map(task -> {
                try { return task.get(20, TimeUnit.SECONDS); } catch (Exception e) { throw new RuntimeException(e); }
            }).sorted().toList());
            assertEquals(1, db.sql("SELECT count(*) FROM scheduled_jobs WHERE contractor_id = ?").param(owner).query(Integer.class).single());
            assertEquals(1, service.list(customer).stream().filter(j -> j.version() > 0).count());
            assertEquals(1, db.sql("SELECT count(*) FROM job_status_updates WHERE quote_id IN (?, ?)")
                .params(first, second).query(Integer.class).single());
        } finally {
            // Delete only this test's UUID-owned fixtures, never application records.
            db.sql("DELETE FROM scheduled_jobs WHERE contractor_id = ?").param(owner).update();
            for (long id : List.of(owner, customer, other, stranger)) users.deleteById(id);
        }
    }
}
