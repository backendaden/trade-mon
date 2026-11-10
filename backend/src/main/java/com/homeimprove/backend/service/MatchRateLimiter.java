package com.homeimprove.backend.service;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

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
    private final ConcurrentHashMap<String, Deque<Long>> recent = new ConcurrentHashMap<>();

    public MatchRateLimiter() {
        this(DEFAULT_LIMIT, DEFAULT_WINDOW_MILLIS);
    }

    public MatchRateLimiter(int limit, long windowMillis) {
        this.limit = limit;
        this.windowMillis = windowMillis;
    }

    public boolean tryAcquire(String clientKey) {
        return tryAcquire(clientKey, System.currentTimeMillis());
    }

    /** The time is a parameter so tests do not have to wait a real minute. */
    boolean tryAcquire(String clientKey, long nowMillis) {
        Deque<Long> times = recent.computeIfAbsent(clientKey == null ? "unknown" : clientKey, k -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && nowMillis - times.peekFirst() >= windowMillis) {
                times.pollFirst();
            }
            if (times.size() >= limit) {
                return false;
            }
            times.addLast(nowMillis);
            return true;
        }
    }
}
