package com.homeimprove.backend;

import com.homeimprove.backend.controller.ContractorScheduleController;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.ContractorScheduleService;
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
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Runs against the existing PostgreSQL schema; every test rolls its data back. */
@SpringBootTest
@Transactional
@org.junit.jupiter.api.Tag("availability-calendar")
class ContractorScheduleTest {
    private static final String BASE = "/api/contractor-schedule";
    private static final String SLOT = """
            {"dayOfWeek":"mon","isAvailable":true,"startTime":"09:00","endTime":"17:00"}
            """;
    @Autowired ContractorScheduleService service;
    @Autowired UserRepository users;
    @Autowired JdbcClient db;
    private MockMvc mvc;
    private long owner, other, customer;

    private long account(String role) {
        User user = new User();
        user.setUsername(UUID.randomUUID().toString());
        user.setPassword("test-only");
        user.setRole(role);
        return users.saveAndFlush(user).getId();
    }

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new ContractorScheduleController(service)).build();
        owner = account("contractor");
        other = account("contractor");
        customer = account("customer");
    }

    private MockHttpServletRequestBuilder as(long id, MockHttpServletRequestBuilder request) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("userId", id);
        return request.session(session).header("X-Requested-With", "TradeMon").contentType("application/json");
    }

    @Test
    void availabilityCrudPersistsAndIsolatesOwners() throws Exception {
        mvc.perform(as(owner, post(BASE + "/availability")).content(SLOT))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.contractorId").value(owner));
        mvc.perform(as(owner, post(BASE + "/availability")).content(SLOT)).andExpect(status().isConflict());
        mvc.perform(as(other, post(BASE + "/availability")).content(SLOT)).andExpect(status().isCreated());
        mvc.perform(as(owner, get(BASE + "/availability"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(as(owner, get(BASE + "/availability/mon"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.isAvailable").value(true));
        mvc.perform(as(owner, put(BASE + "/availability/mon")).content("""
                {"isAvailable":false,"contractorId":%d}
                """.formatted(other))).andExpect(status().isOk()).andExpect(jsonPath("$.contractorId").value(owner));
        assertFalse(service.getAvailability(owner, "mon").isAvailable());
        assertNull(service.getAvailability(owner, "mon").startTime());
        assertTrue(service.getAvailability(other, "mon").isAvailable());
        mvc.perform(as(owner, delete(BASE + "/availability/mon"))).andExpect(status().isNoContent());
        mvc.perform(as(owner, get(BASE + "/availability/mon"))).andExpect(status().isNotFound());
        mvc.perform(as(owner, delete(BASE + "/availability/mon"))).andExpect(status().isNotFound());
        assertEquals(1, service.listAvailability(other).size());
        mvc.perform(as(owner, put(BASE + "/availability/mon")).content(SLOT)).andExpect(status().isNotFound());
    }

    @Test
    void timeOffCrudPersistsAndIsolatesOwners() throws Exception {
        String body = "{\"offDate\":\"2030-02-28\",\"contractorId\":" + other + "}";
        mvc.perform(as(owner, post(BASE + "/time-off")).content(body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.contractorId").value(owner));
        mvc.perform(as(owner, post(BASE + "/time-off")).content(body)).andExpect(status().isConflict());
        mvc.perform(as(other, post(BASE + "/time-off")).content(body)).andExpect(status().isCreated());
        mvc.perform(as(owner, get(BASE + "/time-off"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(as(owner, get(BASE + "/time-off/2030-02-28"))).andExpect(status().isOk());
        mvc.perform(as(owner, put(BASE + "/time-off/2030-02-28")).content("{\"offDate\":\"2030-03-01\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.offDate").value("2030-03-01"));
        mvc.perform(as(owner, get(BASE + "/time-off/2030-02-28"))).andExpect(status().isNotFound());
        mvc.perform(as(other, get(BASE + "/time-off/2030-02-28"))).andExpect(status().isOk());
        mvc.perform(as(owner, delete(BASE + "/time-off/2030-02-28"))).andExpect(status().isNotFound());
        mvc.perform(as(owner, delete(BASE + "/time-off/2030-03-01"))).andExpect(status().isNoContent());
        assertTrue(service.listTimeOff(owner).isEmpty());
        assertEquals(1, service.listTimeOff(other).size());
        mvc.perform(as(owner, put(BASE + "/time-off/2030-03-01")).content(body)).andExpect(status().isNotFound());
    }

    @Test
    void movingTimeOffOntoAnExistingDateReturnsConflict() throws Exception {
        for (String date : new String[]{"2030-01-01", "2030-01-02"}) {
            mvc.perform(as(owner, post(BASE + "/time-off")).content("{\"offDate\":\"" + date + "\"}"))
                    .andExpect(status().isCreated());
        }
        mvc.perform(as(owner, put(BASE + "/time-off/2030-01-01")).content("{\"offDate\":\"2030-01-02\"}"))
                .andExpect(status().isConflict());
        // PostgreSQL aborts this test transaction on the constraint violation; it is rolled back afterward.
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "null", "{bad",
            "{\"dayOfWeek\":\"monday\",\"isAvailable\":false}",
            "{\"dayOfWeek\":\"MON\",\"isAvailable\":false}",
            "{\"dayOfWeek\":\"mon\"}",
            "{\"dayOfWeek\":\"mon\",\"isAvailable\":true}",
            "{\"dayOfWeek\":\"mon\",\"isAvailable\":true,\"startTime\":\"17:00\",\"endTime\":\"09:00\"}",
            "{\"dayOfWeek\":\"mon\",\"isAvailable\":true,\"startTime\":\"09:00\",\"endTime\":\"09:00\"}",
            "{\"dayOfWeek\":\"mon\",\"isAvailable\":false,\"startTime\":\"09:00\"}",
            "{\"dayOfWeek\":\"mon\",\"isAvailable\":true,\"startTime\":\"25:00\",\"endTime\":\"26:00\"}",
            "{\"dayOfWeek\":\"mon\",\"isAvailable\":true,\"startTime\":\"09:00:00.000000001\",\"endTime\":\"17:00\"}"
    })
    void rejectsInvalidAvailabilityWithoutWriting(String body) throws Exception {
        mvc.perform(as(owner, post(BASE + "/availability")).content(body)).andExpect(status().isBadRequest());
        mvc.perform(as(owner, put(BASE + "/availability/mon")).content(body)).andExpect(status().isBadRequest());
        assertTrue(service.listAvailability(owner).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "{bad", "{\"offDate\":\"2030-02-30\"}",
            "{\"offDate\":\"not-a-date\"}", "{\"offDate\":\"0000-01-01\"}"})
    void rejectsInvalidDatesWithoutWriting(String body) throws Exception {
        mvc.perform(as(owner, post(BASE + "/time-off")).content(body)).andExpect(status().isBadRequest());
        mvc.perform(as(owner, put(BASE + "/time-off/2030-01-01")).content(body)).andExpect(status().isBadRequest());
        assertTrue(service.listTimeOff(owner).isEmpty());
    }

    @Test
    void validatesPathsAndDayMismatch() throws Exception {
        mvc.perform(as(owner, put(BASE + "/availability/tue")).content(SLOT)).andExpect(status().isBadRequest());
        mvc.perform(as(owner, get(BASE + "/availability/noday"))).andExpect(status().isBadRequest());
        mvc.perform(as(owner, delete(BASE + "/availability/noday"))).andExpect(status().isBadRequest());
        mvc.perform(as(owner, get(BASE + "/time-off/2030-02-30"))).andExpect(status().isBadRequest());
        mvc.perform(as(owner, delete(BASE + "/time-off/nodate"))).andExpect(status().isBadRequest());
    }

    @Test
    void requiresSessionContractorRoleAndCustomHeaderForEveryMutation() throws Exception {
        for (String resource : new String[]{"availability", "time-off"}) {
            String path = BASE + "/" + resource;
            String key = resource.equals("availability") ? "/mon" : "/2030-01-01";
            String body = resource.equals("availability") ? SLOT : "{\"offDate\":\"2030-01-01\"}";
            for (var request : new MockHttpServletRequestBuilder[]{get(path), get(path + key),
                    post(path).content(body), put(path + key).content(body), delete(path + key)}) {
                mvc.perform(request.header("X-Requested-With", "TradeMon").contentType("application/json"))
                        .andExpect(status().isUnauthorized());
                mvc.perform(as(customer, request)).andExpect(status().isForbidden());
                mvc.perform(as(Long.MAX_VALUE, request)).andExpect(status().isUnauthorized());
            }
            for (var request : new MockHttpServletRequestBuilder[]{post(path).content(body),
                    put(path + key).content(body), delete(path + key)}) {
                MockHttpSession session = new MockHttpSession(); session.setAttribute("userId", owner);
                mvc.perform(request.session(session).contentType("application/json")).andExpect(status().isForbidden());
            }
            mvc.perform(as(owner, get(path)).param("contractorId", Long.toString(other)))
                    .andExpect(status().isBadRequest());
            mvc.perform(options(path).header("Origin", "https://untrusted.example")
                    .header("Access-Control-Request-Method", "POST")
                    .header("Access-Control-Request-Headers", "X-Requested-With"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void ordersWeeklySlotsAndDatesAndPreservesMicroseconds() throws Exception {
        for (String day : new String[]{"sun", "wed", "mon"}) {
            mvc.perform(as(owner, post(BASE + "/availability")).content(SLOT.replace("mon", day)))
                    .andExpect(status().isCreated());
        }
        assertEquals(java.util.List.of("mon", "wed", "sun"), service.listAvailability(owner).stream()
                .map(com.homeimprove.backend.model.ContractorAvailability::dayOfWeek).toList());
        mvc.perform(as(owner, put(BASE + "/availability/mon")).content("""
                {"isAvailable":true,"startTime":"09:00:00.123456","endTime":"17:00:00.654321"}
                """)).andExpect(status().isOk());
        assertEquals(123456000, service.getAvailability(owner, "mon").startTime().getNano());
        for (String date : new String[]{"2030-01-02", "2024-02-29", "2030-01-01"}) {
            mvc.perform(as(owner, post(BASE + "/time-off")).content("{\"offDate\":\"" + date + "\"}"))
                    .andExpect(status().isCreated());
        }
        assertEquals("2024-02-29", service.listTimeOff(owner).getFirst().offDate().toString());
        mvc.perform(as(owner, put(BASE + "/time-off/2024-02-29")).content("{\"offDate\":\"2024-02-29\"}"))
                .andExpect(status().isOk());
    }
}
