package com.homeimprove.backend;

import com.homeimprove.backend.controller.ApiExceptionHandler;
import com.homeimprove.backend.controller.FavoriteController;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.FavoriteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Original requirement: save, view and remove favorite contractors, scoped to the signed-in customer. */
@SpringBootTest
@Transactional
@org.junit.jupiter.api.Tag("favorites")
class FavoriteTest {
    @Autowired FavoriteService favorites;
    @Autowired UserRepository users;
    private MockMvc mvc;
    private long customer, otherCustomer, contractor;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new FavoriteController(favorites))
                .setControllerAdvice(new ApiExceptionHandler()).build();
        customer = account("customer");
        otherCustomer = account("customer");
        contractor = account("contractor");
    }

    private long account(String role) {
        User user = new User();
        user.setUsername(UUID.randomUUID().toString());
        user.setPassword("test-only");
        user.setRole(role);
        return users.saveAndFlush(user).getId();
    }

    private MockHttpSession session(long userId) {
        var session = new MockHttpSession();
        session.setAttribute("userId", userId);
        return session;
    }

    private String body(long target) {
        return "{\"customerId\":" + otherCustomer + ",\"contractorId\":" + target + "}";
    }

    @Test
    void addViewAndRemoveUseSessionOwnershipAndAreIdempotent() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/favorites").session(session(customer)).header("X-Requested-With", "TradeMon")
                    .contentType("application/json").content(body(contractor)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contractorId").value(contractor));
        }
        mvc.perform(get("/api/favorites").session(session(customer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].contractorId").value(contractor));
        mvc.perform(get("/api/favorites").session(session(otherCustomer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete("/api/favorites").session(session(otherCustomer)).header("X-Requested-With", "TradeMon")
                .contentType("application/json").content(body(contractor))).andExpect(status().isOk());
        mvc.perform(get("/api/favorites").session(session(customer))).andExpect(jsonPath("$.length()").value(1));
        for (int i = 0; i < 2; i++) {
            mvc.perform(delete("/api/favorites").session(session(customer)).header("X-Requested-With", "TradeMon")
                    .contentType("application/json").content(body(contractor))).andExpect(status().isOk());
        }
        mvc.perform(get("/api/favorites").session(session(customer))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anonymousRequestsAndInvalidRolesOrTargetsAreRejected() throws Exception {
        mvc.perform(get("/api/favorites")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/favorites").header("X-Requested-With", "TradeMon")
                .contentType("application/json").content(body(contractor))).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/favorites").header("X-Requested-With", "TradeMon")
                .contentType("application/json").content(body(contractor))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/favorites").session(session(contractor))).andExpect(status().isBadRequest());
        for (long target : new long[] {otherCustomer, Long.MAX_VALUE}) {
            mvc.perform(post("/api/favorites").session(session(customer)).header("X-Requested-With", "TradeMon")
                    .contentType("application/json").content(body(target)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
        }
    }

    @Test
    void writesRequireClientHeaderAndNumericContractorId() throws Exception {
        mvc.perform(post("/api/favorites").session(session(customer))
                .contentType("application/json").content(body(contractor))).andExpect(status().isNotFound());
        mvc.perform(post("/api/favorites").session(session(customer)).header("X-Requested-With", "TradeMon")
                .contentType("application/json").content("{\"contractorId\":\"letters\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
    }
}
