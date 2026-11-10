package com.homeimprove.backend.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchRateLimiterTest {

    @Test
    void blocksTheRunAfterTheLimitAndAllowsItAgainWhenTheWindowPasses() {
        MatchRateLimiter limiter = new MatchRateLimiter(3, 1000);
        assertTrue(limiter.tryAcquire("a", 0));
        assertTrue(limiter.tryAcquire("a", 100));
        assertTrue(limiter.tryAcquire("a", 200));
        assertFalse(limiter.tryAcquire("a", 300));
        assertTrue(limiter.tryAcquire("a", 1001)); // the first run has left the window
    }

    @Test
    void eachClientHasItsOwnAllowance() {
        MatchRateLimiter limiter = new MatchRateLimiter(1, 1000);
        assertTrue(limiter.tryAcquire("a", 0));
        assertFalse(limiter.tryAcquire("a", 1));
        assertTrue(limiter.tryAcquire("b", 1));
    }
}
