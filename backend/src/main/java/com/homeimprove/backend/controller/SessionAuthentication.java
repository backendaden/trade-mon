package com.homeimprove.backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Shared session identity and lifecycle; request parameters never identify the acting user. */
final class SessionAuthentication {
    private static final Logger log = LoggerFactory.getLogger(SessionAuthentication.class);
    private static final String USER_ID = "userId";
    private static final String CLIENT_HEADER = "X-Requested-With";
    private static final String CLIENT_NAME = "TradeMon";
    private static final int SESSION_TIMEOUT_SECONDS = 30 * 60;

    private SessionAuthentication() {}

    static Long userId(HttpServletRequest request) {
        var session = request.getSession(false);
        Object identity = session == null ? null : session.getAttribute(USER_ID);
        if (identity instanceof Long id && id > 0) return id;
        if (identity != null) log.warn("Security event: invalid session identity rejected");
        return null;
    }

    static boolean isAppRequest(HttpServletRequest request) {
        return CLIENT_NAME.equals(request.getHeader(CLIENT_HEADER));
    }

    static void start(HttpServletRequest request, Long userId) {
        // Only the real browser client opts in; preserve existing API responses.
        if (!isAppRequest(request)) return;
        end(request);
        var session = request.getSession(true);
        session.setAttribute(USER_ID, userId);
        session.setMaxInactiveInterval(SESSION_TIMEOUT_SECONDS);
    }

    static void end(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
    }
}
