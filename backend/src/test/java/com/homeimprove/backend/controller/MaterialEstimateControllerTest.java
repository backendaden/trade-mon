package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.MaterialEstimate;
import com.homeimprove.backend.model.MaterialEstimateRequest;
import com.homeimprove.backend.service.MaterialEstimateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MaterialEstimateControllerTest {
    private MaterialEstimateService service;
    private MockMvc mvc;
    private static final String BODY = """
        {"projectRequestId":9,"contractorId":999,"totalCost":0,
         "materials":[{"name":"Pipe","quantity":"2","unitCost":"3.25"}]}
        """;

    @BeforeEach
    void setup() {
        service = mock(MaterialEstimateService.class);
        mvc = MockMvcBuilders.standaloneSetup(new MaterialEstimateController(service)).build();
    }
    @Test
    void editRequiresHeaderAndUsesSessionIdentityAndServerTotal() throws Exception {
        var session = new MockHttpSession(); session.setAttribute("userId", 7L);
        mvc.perform(put("/api/material-estimates/12").session(session)
            .contentType("application/json").content(BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
        MaterialEstimate saved = mock(MaterialEstimate.class);
        when(saved.getId()).thenReturn(12L); when(saved.getProjectRequestId()).thenReturn(9L);
        when(saved.getTotalCost()).thenReturn(new BigDecimal("6.50"));
        when(service.update(eq(7L),eq(12L),any())).thenReturn(saved);
        mvc.perform(put("/api/material-estimates/12").session(session).header("X-Requested-With","TradeMon")
            .contentType("application/json").content(BODY)).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalCost").value(6.50));
        verify(service).update(eq(7L),eq(12L),any());
    }
    @Test
    void listUsesTheSessionAndRejectsIdentityOverrides() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("userId", 7L);
        mvc.perform(get("/api/material-estimates").session(session))
                .andExpect(status().isOk()).andExpect(content().json("[]"))
                .andExpect(header().string("Cache-Control", "no-store"));
        verify(service).visibleEstimates(7L);
        mvc.perform(get("/api/material-estimates").session(session).param("userId", "99"))
                .andExpect(status().isBadRequest());
        verifyNoMoreInteractions(service);
    }

    @Test
    void listReportsExpiredSessionsAndDatabaseErrors() throws Exception {
        when(service.visibleEstimates(null)).thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in."));
        mvc.perform(get("/api/material-estimates")).andExpect(status().isUnauthorized());
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("userId", 7L);
        when(service.visibleEstimates(7L)).thenThrow(new DataIntegrityViolationException("private details"));
        mvc.perform(get("/api/material-estimates").session(session)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Could not save or load the estimate data. Please try again later."));
    }

    @Test
    void usesSessionIdentityAndServerTotal() throws Exception {
        MockHttpSession session = new MockHttpSession(); session.setAttribute("userId", 7L);
        MaterialEstimate saved = mock(MaterialEstimate.class);
        when(saved.getId()).thenReturn(12L);
        when(saved.getProjectRequestId()).thenReturn(9L);
        when(saved.getTotalCost()).thenReturn(new BigDecimal("6.50"));
        when(service.submit(eq(7L), any())).thenReturn(saved);
        mvc.perform(post("/api/material-estimates").session(session).contentType("application/json")
                .header("X-Requested-With", "TradeMon").content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.totalCost").value(6.50))
                .andExpect(jsonPath("$.id").value(12));
        verify(service).submit(eq(7L), any(MaterialEstimateRequest.class));
    }
    @Test
    void rejectsMissingHeaderAndMalformedJson() throws Exception {
        mvc.perform(post("/api/material-estimates").contentType("application/json").content(BODY))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/material-estimates").contentType("application/json")
                .header("X-Requested-With", "TradeMon").content("{bad"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
        verifyNoInteractions(service);
    }
    @Test
    void reportsMissingSessionAndValidationErrors() throws Exception {
        when(service.submit(isNull(), any())).thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in again."));
        mvc.perform(post("/api/material-estimates").contentType("application/json")
                .header("X-Requested-With", "TradeMon").content(BODY))
                .andExpect(status().isUnauthorized());
        doThrow(new IllegalArgumentException("Choose a project.")).when(service).submit(isNull(), any());
        mvc.perform(post("/api/material-estimates").contentType("application/json")
                .header("X-Requested-With", "TradeMon").content(BODY))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Choose a project."));
    }
    @Test
    void hidesDatabaseDetailsAndRejectsForeignOrigin() throws Exception {
        when(service.submit(isNull(), any())).thenThrow(new DataIntegrityViolationException("private database details"));
        mvc.perform(post("/api/material-estimates").contentType("application/json")
                .header("X-Requested-With", "TradeMon").content(BODY))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Could not save or load the estimate data. Please try again later."));
        mvc.perform(options("/api/material-estimates").header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "X-Requested-With"))
                .andExpect(status().isForbidden());
    }
}
