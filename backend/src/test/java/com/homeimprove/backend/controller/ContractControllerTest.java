package com.homeimprove.backend.controller;

import com.homeimprove.backend.service.ContractService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.junit.jupiter.api.Tag("e-signatures")
class ContractControllerTest {
    private final ContractService contracts = mock(ContractService.class);
    private final MockHttpSession session = new MockHttpSession();
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        session.setAttribute("userId", 7L);
        mvc = MockMvcBuilders.standaloneSetup(new ContractController(contracts)).build();
    }

    @Test
    void usesSessionDespiteForgedUserId() throws Exception {
        mvc.perform(post("/api/contracts/12/sign?userId=9").session(session)
                        .header("X-Requested-With", "TradeMon").contentType("application/json")
                        .content("{\"fullName\":\"Dana Reyes\",\"agreed\":true}"))
                .andExpect(status().isOk());
        verify(contracts).sign(12L, 7L, "Dana Reyes", true);
        verifyNoMoreInteractions(contracts);
    }

    @Test
    void refusesRequestsWithoutALoginSession() throws Exception {
        mvc.perform(get("/api/contracts"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").exists());
        verifyNoInteractions(contracts);
    }

    @Test
    void createNeedsTheAppHeaderAndHidesDatabaseErrors() throws Exception {
        mvc.perform(post("/api/contracts").session(session).contentType("application/json").content("{}"))
                .andExpect(status().isNotFound());

        when(contracts.create(eq(7L), any())).thenThrow(new DataAccessResourceFailureException("private details"));
        mvc.perform(post("/api/contracts").session(session).header("X-Requested-With", "TradeMon")
                        .contentType("application/json").content("{\"customerUsername\":\"dana\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Could not save or load the contract. Please try again."));
    }

    @Test
    void rejectsMalformedJsonAndInvalidContractId() throws Exception {
        mvc.perform(post("/api/contracts").session(session)
                        .header("X-Requested-With", "TradeMon").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
        mvc.perform(get("/api/contracts/abc").session(session))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(contracts);
    }
}
