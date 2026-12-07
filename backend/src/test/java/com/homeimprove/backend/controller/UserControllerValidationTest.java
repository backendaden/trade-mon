package com.homeimprove.backend.controller;

import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.AccountService;
import com.homeimprove.backend.service.WorkPhotoService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UserControllerValidationTest {
    @Test
    void lettersInExperienceReturnReadableErrorBeforeRegistration() throws Exception {
        var accounts = mock(AccountService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new UserController(mock(UserRepository.class), accounts,
                mock(WorkPhotoService.class))).setControllerAdvice(new ApiExceptionHandler()).build();
        var account = new MockMultipartFile("account", "", "application/json",
                "{\"role\":\"contractor\",\"experienceYears\":\"letters\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/users/signup").file(account)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("numbers")));
        verifyNoInteractions(accounts);
    }

    @Test
    void databaseFailuresDoNotExposeInternalDetails() throws Exception {
        var users = mock(UserRepository.class);
        when(users.findAll()).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private connection details"));
        var mvc = MockMvcBuilders.standaloneSetup(new UserController(users, mock(AccountService.class),
                mock(WorkPhotoService.class))).setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(get("/api/users")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Could not save or load your information. Please try again."));
    }
}
