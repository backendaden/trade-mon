package com.homeimprove.backend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.jupiter.api.Assertions.*;

class SessionAuthenticationTest {
    @Test
    void identityNeverComesFromRequestAndAnonymousReadsDoNotCreateSessions() {
        var request = new MockHttpServletRequest();
        request.setParameter("userId", "42");
        assertNull(SessionAuthentication.userId(request));
        assertNull(request.getSession(false));
        request.getSession().setAttribute("userId", "42");
        assertNull(SessionAuthentication.userId(request));
        request.getSession().setAttribute("userId", 42L);
        assertEquals(42L, SessionAuthentication.userId(request));
    }

    @Test
    void loginRotatesExistingSessionAndLogoutInvalidatesIt() {
        var request = new MockHttpServletRequest();
        request.addHeader("X-Requested-With", "TradeMon");
        var old = request.getSession();
        SessionAuthentication.start(request, 42L);
        assertNotEquals(old.getId(), request.getSession().getId());
        assertEquals(1800, request.getSession().getMaxInactiveInterval());
        assertEquals(42L, SessionAuthentication.userId(request));
        SessionAuthentication.end(request);
        assertNull(request.getSession(false));
    }
}
