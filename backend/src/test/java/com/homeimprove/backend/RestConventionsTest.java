package com.homeimprove.backend;

import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The REST conventions in docs/API.md, checked through the real web layer and database. */
@SpringBootTest
@Transactional
class RestConventionsTest {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private static String unique() {
        return "rest" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private static String login(String username, String password) {
        return """
            {"login": "%s", "password": "%s"}""".formatted(username, password);
    }

    @Test
    void signupAnswers201WithALocationThatCanBeReadBack() throws Exception {
        String name = unique();
        var account = new MockMultipartFile("account", "", "application/json", """
            {"firstName": "Rest", "lastName": "Tester", "username": "%s", "email": "%s@example.com",
             "phone": "724-555-0199", "password": "Testpass123!", "role": "customer", "serviceArea": "16001"}
            """.formatted(name, name).getBytes());
        MvcResult created = mvc.perform(multipart("/api/users/signup").file(account)
                        .header("X-Requested-With", "TradeMon"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.matchesPattern(".*/api/users/\\d+$")))
                .andReturn();
        // Signing up starts a fresh session (the old one is replaced, which prevents session fixation).
        MockHttpSession session = (MockHttpSession) created.getRequest().getSession(false);
        String location = created.getResponse().getHeader("Location");
        assertNotNull(location);
        mvc.perform(get(location.substring(location.indexOf("/api/"))).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(name))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void creatingAProjectAnswers201AndOnlyTheOwnerSeesTheirFullProfile() throws Exception {
        User customer = new User();
        customer.setUsername(unique()); customer.setPassword("testpass"); customer.setRole("customer");
        customer = users.saveAndFlush(customer);
        MockHttpSession session = (MockHttpSession) mvc.perform(post("/api/users/login").header("X-Requested-With", "TradeMon")
                .contentType("application/json").content(login(customer.getUsername(), "testpass")))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);

        MvcResult created = mvc.perform(post("/api/project-requests").session(session)
                        .header("X-Requested-With", "TradeMon").contentType("application/json")
                        .content("""
                            {"trade": "Plumbing", "description": "Kitchen sink leaks under the cabinet.", "location": "16001"}"""))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
        String location = created.getResponse().getHeader("Location");
        mvc.perform(get(location.substring(location.indexOf("/api/")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.trade").value("Plumbing"));

        mvc.perform(get("/api/users/" + (customer.getId() + 1)).session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/" + customer.getId())).andExpect(status().isUnauthorized());
    }

    @Test
    void repeatedWrongPasswordsLockTheAccountWith429AndRetryAfter() throws Exception {
        User user = new User();
        user.setUsername(unique()); user.setPassword("testpass"); user.setRole("customer");
        users.saveAndFlush(user);
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/users/login").header("X-Requested-With", "TradeMon")
                    .contentType("application/json").content(login(user.getUsername(), "wrong")))
                    .andExpect(status().isUnauthorized());
        }
        // Even the right password is refused until the window passes.
        MvcResult locked = mvc.perform(post("/api/users/login").header("X-Requested-With", "TradeMon")
                        .contentType("application/json").content(login(user.getUsername(), "testpass")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andReturn();
        assertTrue(Long.parseLong(locked.getResponse().getHeader("Retry-After")) > 0);
    }
}
