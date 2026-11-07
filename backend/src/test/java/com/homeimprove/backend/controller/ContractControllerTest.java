package com.homeimprove.backend.controller;

import com.homeimprove.backend.service.ContractService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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
    void usesSessionDespiteForgedCustomerIdAndReturnsSafeDatabaseError() throws Exception {
        var signature = new ContractService.Signing("Alex Rivera", true);
        when(contracts.sign(7L, 12L, signature)).thenThrow(new DataAccessResourceFailureException("private details"));
        mvc.perform(post("/api/contracts/12/sign?customerId=9").session(session)
                .header("X-Requested-With", "TradeMon").contentType("application/json")
                .content("{\"fullName\":\"Alex Rivera\",\"agreed\":true}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Could not save or load the contract. Please try again."));
        verify(contracts).sign(7L, 12L, signature);
    }

    @Test
    void rejectsMalformedJsonAndInvalidContractId() throws Exception {
        mvc.perform(post("/api/contracts/12/sign").session(session)
                .header("X-Requested-With", "TradeMon").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
        mvc.perform(post("/api/contracts/abc/sign").session(session)
                .header("X-Requested-With", "TradeMon").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(contracts);
    }
}
