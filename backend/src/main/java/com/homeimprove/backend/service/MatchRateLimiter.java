package com.homeimprove.backend.service;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Security function: stops one client from running the matching process over
 * and over (each run reads every contractor in a trade and writes a report).
 * Allows {@code limit} runs per {@code windowMillis} for each client key,
 * using a sliding window kept in memory.
 */
@Component
public class MatchRateLimiter {

    private static final int DEFAULT_LIMIT = 30;
    private static final long DEFAULT_WINDOW_MILLIS = 60_000;

    private final int limit;
    private final long windowMillis;
    private final Map<String, Deque<Long>> recent = new HashMap<>();
    private long nextCleanupMillis = Long.MIN_VALUE;

    public MatchRateLimiter() {
        this(DEFAULT_LIMIT, DEFAULT_WINDOW_MILLIS);
    }

    public MatchRateLimiter(int limit, long windowMillis) {
        if (limit <= 0 || windowMillis <= 0) throw new IllegalArgumentException("Rate limits and windows must be positive.");
        this.limit = limit;
        this.windowMillis = windowMillis;
    }

    public boolean tryAcquire(String clientKey) {
        return tryAcquire(clientKey, System.currentTimeMillis());
    }

    /** The time is a parameter so tests do not have to wait a real minute. */
    synchronized boolean tryAcquire(String clientKey, long nowMillis) {
        removeExpiredClients(nowMillis);
        Deque<Long> times = recent.computeIfAbsent(clientKey == null ? "unknown" : clientKey, k -> new ArrayDeque<>());
        while (!times.isEmpty() && nowMillis - times.peekFirst() >= windowMillis) {
            times.pollFirst();
        }
        if (times.size() >= limit) return false;
        times.addLast(nowMillis);
        return true;
    }

    private void removeExpiredClients(long nowMillis) {
        if (nowMillis < nextCleanupMillis) return;
        recent.entrySet().removeIf(entry -> nowMillis - entry.getValue().peekLast() >= windowMillis);
        nextCleanupMillis = nowMillis + windowMillis;
    }
}
