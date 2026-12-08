package com.homeimprove.backend.service;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Security function: slows down password guessing on the login endpoint.
 *
 * Failed logins are counted in a sliding 15 minute window, two ways:
 * <ul>
 *   <li>per account (the username or email typed): after {@value #MAX_FAILURES_PER_ACCOUNT}
 *       failures that account cannot be logged into from anywhere until the window passes,</li>
 *   <li>per network address: after {@value #MAX_FAILURES_PER_ADDRESS} failures that address
 *       cannot log in at all, which stops one client trying a few passwords on many accounts.</li>
 * </ul>
 * A successful login clears the account's count. The answer while locked is 429 Too Many
 * Requests with a Retry-After header, and it never says whether the account exists.
 * Counts live in memory, so a server restart clears them.
 */
@Component
public class LoginAttemptGuard {

    public static final int MAX_FAILURES_PER_ACCOUNT = 5;
    public static final int MAX_FAILURES_PER_ADDRESS = 20;
    public static final long WINDOW_MILLIS = 15 * 60_000L;

    private final Map<String, Deque<Long>> failures = new HashMap<>();

    /** Seconds until this account and address may try again; 0 when a try is allowed now. */
    public long secondsLocked(String login, String address) {
        return secondsLocked(login, address, System.currentTimeMillis());
    }

    public void recordFailure(String login, String address) {
        recordFailure(login, address, System.currentTimeMillis());
    }

    /** A correct password clears the account's failures (the address count still expires on its own). */
    public synchronized void recordSuccess(String login) {
        failures.remove(accountKey(login));
    }

    synchronized long secondsLocked(String login, String address, long now) {
        long account = waitFor(accountKey(login), MAX_FAILURES_PER_ACCOUNT, now);
        long network = waitFor(addressKey(address), MAX_FAILURES_PER_ADDRESS, now);
        return Math.max(account, network);
    }

    synchronized void recordFailure(String login, String address, long now) {
        add(accountKey(login), now);
        add(addressKey(address), now);
    }

    /** Milliseconds until the oldest failure in a full window expires, as whole seconds (rounded up). */
    private long waitFor(String key, int limit, long now) {
        Deque<Long> times = prune(key, now);
        if (times == null || times.size() < limit) return 0;
        long millis = times.peekFirst() + WINDOW_MILLIS - now;
        return Math.max(1, (millis + 999) / 1000);
    }

    private void add(String key, long now) {
        Deque<Long> times = prune(key, now);
        if (times == null) {
            times = new ArrayDeque<>();
            failures.put(key, times);
        }
        times.addLast(now);
    }

    /** Drops failures older than the window, and the key itself when none are left. */
    private Deque<Long> prune(String key, long now) {
        Deque<Long> times = failures.get(key);
        if (times == null) return null;
        while (!times.isEmpty() && now - times.peekFirst() >= WINDOW_MILLIS) {
            times.pollFirst();
        }
        if (times.isEmpty()) {
            failures.remove(key);
            return null;
        }
        return times;
    }

    private static String accountKey(String login) {
        return "account:" + (login == null ? "" : login.trim().toLowerCase(Locale.ROOT));
    }

    private static String addressKey(String address) {
        return "address:" + (address == null ? "unknown" : address);
    }
}
