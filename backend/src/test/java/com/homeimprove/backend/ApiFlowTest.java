package com.homeimprove.backend;

import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * One customer and two contractors go through the main use cases over HTTP, against the real
 * database: post and edit a project, quote, withdraw, estimate materials, accept, complete the
 * job, rate, and run matching with its history and exports. Checks status codes, headers and
 * who may do what at each step.
 */
@SpringBootTest
@Transactional
class ApiFlowTest {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    private MockMvc mvc;
    private User customer, contractor, rival;
    private MockHttpSession customerSession, contractorSession, rivalSession;

    @BeforeEach
    void setup() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        customer = account("customer", null);
        contractor = account("contractor", "Plumbing");
        rival = account("contractor", "Plumbing");
        customerSession = login(customer);
        contractorSession = login(contractor);
        rivalSession = login(rival);
    }

    private User account(String role, String trade) {
        User user = new User();
        user.setUsername("flow" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        user.setPassword("testpass");
        user.setRole(role);
        user.setTrade(trade);
        user.setServiceArea("16001");
        user.setExperienceYears(trade == null ? null : 8);
        user.setSkills("Leak repair, Drains");
        return users.saveAndFlush(user);
    }

    private MockHttpSession login(User user) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/users/login").header("X-Requested-With", "TradeMon")
                        .contentType("application/json")
                        .content("{\"login\": \"" + user.getUsername() + "\", \"password\": \"testpass\"}"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    /** A request from the app: session cookie, the app header, and a JSON body when given. */
    private static MockHttpServletRequestBuilder as(MockHttpSession session, MockHttpServletRequestBuilder request, String json) {
        request.session(session).header("X-Requested-With", "TradeMon");
        return json == null ? request : request.contentType("application/json").content(json);
    }

    private static long idFrom(MvcResult result) {
        String location = result.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    private static String path(MvcResult result) {
        String location = result.getResponse().getHeader("Location");
        return location.substring(location.indexOf("/api/"));
    }

    @Test
    void aJobFromPostingToRatingOverTheApi() throws Exception {
        // Post, edit, list and match a project.
        mvc.perform(post("/api/project-requests").contentType("application/json")
                        .header("X-Requested-With", "TradeMon").content("{\"trade\": \"Plumbing\"}"))
                .andExpect(status().isUnauthorized());
        MvcResult posted = mvc.perform(as(customerSession, post("/api/project-requests"),
                        "{\"trade\": \"Plumbing\", \"description\": \"Kitchen sink drain leaks\", \"location\": \"16001\"}"))
                .andExpect(status().isCreated()).andExpect(header().exists("Location")).andReturn();
        long project = idFrom(posted);
        mvc.perform(get(path(posted))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("open"));
        mvc.perform(as(customerSession, put("/api/project-requests/" + project),
                        "{\"trade\": \"Plumbing\", \"description\": \"Kitchen sink drain leaks badly\", \"location\": \"16001\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.description").value(containsString("badly")));
        mvc.perform(as(rivalSession, put("/api/project-requests/" + project),
                        "{\"trade\": \"Plumbing\", \"description\": \"x\", \"location\": \"16001\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(as(customerSession, get("/api/project-requests?customerId=" + customer.getId()), null))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(project));
        mvc.perform(as(contractorSession, get("/api/project-requests?openForContractorId=" + contractor.getId()), null))
                .andExpect(status().isOk()).andExpect(content().string(containsString("badly")));
        mvc.perform(get("/api/project-requests/" + project + "/matches")).andExpect(status().isOk());
        mvc.perform(as(customerSession, post("/api/project-requests/suggest"), "{\"description\": \"Leaking kitchen faucet\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trade").value("Plumbing"));
        mvc.perform(as(customerSession, post("/api/project-requests/" + project + "/rough-materials"), null))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isNotEmpty());

        // Two quotes: one is edited, the other withdrawn.
        String start = LocalDate.now().plusDays(10).toString();
        String quote = "{\"projectRequestId\": " + project + ", \"jobTitle\": \"Drain repair\", \"description\": \"Replace the trap\","
                + " \"price\": 250.00, \"estimatedDays\": 1, \"hours\": 3, \"startDate\": \"" + start + "\"}";
        MvcResult sent = mvc.perform(as(contractorSession, post("/api/quotes"), quote))
                .andExpect(status().isCreated()).andReturn();
        long quoteId = idFrom(sent);
        mvc.perform(as(contractorSession, get(path(sent)), null)).andExpect(status().isOk());
        mvc.perform(as(contractorSession, put("/api/quotes/" + quoteId), quote.replace("250.00", "240.00")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.price").value(240.0));
        long rivalQuote = idFrom(mvc.perform(as(rivalSession, post("/api/quotes"), quote)).andExpect(status().isCreated()).andReturn());
        mvc.perform(as(contractorSession, delete("/api/quotes/" + rivalQuote), null)).andExpect(status().isBadRequest());
        mvc.perform(as(rivalSession, delete("/api/quotes/" + rivalQuote), null)).andExpect(status().isOk());
        mvc.perform(as(customerSession, get("/api/project-requests/" + project + "/quotes"), null))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(as(contractorSession, get("/api/project-requests/" + project + "/quotes"), null))
                .andExpect(status().isForbidden());
        mvc.perform(as(customerSession, get("/api/quotes?customerId=" + customer.getId()), null)).andExpect(status().isOk());

        // A material estimate: only its contractor and the project's customer can read it.
        MvcResult estimate = mvc.perform(as(contractorSession, post("/api/material-estimates"),
                        "{\"projectRequestId\": " + project + ", \"materials\": [{\"name\": \"P-trap\", \"quantity\": 1, \"unitCost\": 12.50}]}"))
                .andExpect(status().isCreated()).andReturn();
        mvc.perform(as(customerSession, get(path(estimate)), null)).andExpect(status().isOk());
        mvc.perform(as(rivalSession, get(path(estimate)), null)).andExpect(status().isNotFound());
        mvc.perform(as(contractorSession, delete(path(estimate)), null)).andExpect(status().isOk());

        // No rating before the job is done.
        String rating = "{\"contractorId\": " + contractor.getId() + ", \"stars\": 5, \"comment\": \"Neat and tidy work\"}";
        mvc.perform(as(customerSession, post("/api/ratings"), rating)).andExpect(status().isBadRequest());

        // Accept, then the project is locked and the contractor completes the job.
        mvc.perform(as(customerSession, post("/api/quotes/" + quoteId + "/accept"), "{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("accepted"));
        mvc.perform(as(customerSession, delete("/api/project-requests/" + project), null)).andExpect(status().isBadRequest());
        mvc.perform(as(contractorSession, put("/api/job-status/" + quoteId), "{\"status\": \"completed\", \"note\": \"All done\"}"))
                .andExpect(status().isOk());
        mvc.perform(as(customerSession, get("/api/job-status/view"), null)).andExpect(status().isOk());

        // Now the customer can rate, read the review back, and delete it.
        mvc.perform(as(customerSession, get("/api/ratings/mine"), null))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].quoteId").value(quoteId));
        mvc.perform(as(customerSession, post("/api/ratings"), rating)).andExpect(status().isOk());
        MvcResult reviews = mvc.perform(get("/api/ratings?contractorId=" + contractor.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].stars").value(5))
                .andExpect(jsonPath("$[0].customerId").doesNotExist()).andReturn();
        long ratingId = Long.parseLong(reviews.getResponse().getContentAsString().replaceAll("(?s).*?\"id\":(\\d+).*", "$1"));
        mvc.perform(as(contractorSession, delete("/api/ratings/" + ratingId), null)).andExpect(status().isForbidden());
        mvc.perform(as(customerSession, delete("/api/ratings/" + ratingId), null)).andExpect(status().isOk());
    }

    @Test
    void matchingRunsAreSavedAndExportedForTheirOwnerOnly() throws Exception {
        mvc.perform(get("/api/match/weights")).andExpect(status().isOk()).andExpect(jsonPath("$.meaning.distance").exists());
        MvcResult run = mvc.perform(as(customerSession, get("/api/match/run?trade=Plumbing&zip=16001&description=drain leak&importance=3,2,2,2,1,2,2"), null))
                .andExpect(status().isOk()).andExpect(jsonPath("$.results.length()", greaterThanOrEqualTo(2))).andReturn();
        String runId = run.getResponse().getContentAsString().replaceAll("(?s).*?\"runId\":\"([^\"]+)\".*", "$1");
        mvc.perform(as(customerSession, get("/api/match/history"), null)).andExpect(status().isOk())
                .andExpect(content().string(containsString(runId)));
        mvc.perform(as(customerSession, get("/api/match/history/" + runId + "/export"), null)).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")));
        mvc.perform(as(customerSession, get("/api/match/history/" + runId + "/report"), null)).andExpect(status().isOk());
        mvc.perform(as(contractorSession, get("/api/match/history/" + runId + "/report"), null))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/api/match?trade=Plumbing&zip=16001")).andExpect(status().isOk());
        mvc.perform(get("/api/match/run?trade=Painting&zip=16001")).andExpect(status().isBadRequest());
    }
}
