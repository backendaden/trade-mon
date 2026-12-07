package com.homeimprove.backend.controller;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Reads the logged-in user's id from the server-side session. Every controller
 * identifies the caller the same way through here, and never trusts an id sent
 * in the request. Returns null when there is no session (no one is logged in).
 */
final class SessionUser {

    private SessionUser() {
    }

    static Long idOf(HttpServletRequest request) {
        var session = request.getSession(false);
        return session == null ? null : (Long) session.getAttribute("userId");
    }
}
