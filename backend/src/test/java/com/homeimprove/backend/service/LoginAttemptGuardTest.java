package com.homeimprove.backend.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginAttemptGuardTest {

    private static final long MINUTE = 60_000;

    @Test
    void fiveWrongPasswordsLockTheAccountForFifteenMinutes() {
        LoginAttemptGuard guard = new LoginAttemptGuard();
        for (int i = 0; i < 4; i++) guard.recordFailure("Dave", "1.1.1.1", 0);
        assertEquals(0, guard.secondsLocked("dave", "1.1.1.1", 0), "four failures still allowed");
        guard.recordFailure("dave", "1.1.1.1", 0);
        assertEquals(15 * 60, guard.secondsLocked("DAVE", "9.9.9.9", 0), "locked from any address, any case");
        assertTrue(guard.secondsLocked("dave", "1.1.1.1", 10 * MINUTE) > 0);
        assertEquals(0, guard.secondsLocked("dave", "1.1.1.1", 15 * MINUTE), "the window passes");
    }

    @Test
    void aCorrectPasswordClearsTheAccountCount() {
        LoginAttemptGuard guard = new LoginAttemptGuard();
        for (int i = 0; i < 4; i++) guard.recordFailure("maria", "2.2.2.2", 0);
        guard.recordSuccess("maria");
        guard.recordFailure("maria", "2.2.2.2", 0);
        assertEquals(0, guard.secondsLocked("maria", "2.2.2.2", 0));
    }

    @Test
    void oneAddressGuessingManyAccountsIsLockedToo() {
        LoginAttemptGuard guard = new LoginAttemptGuard();
        for (int i = 0; i < 20; i++) guard.recordFailure("user" + i, "3.3.3.3", 0);
        assertTrue(guard.secondsLocked("someone-new", "3.3.3.3", 0) > 0);
        assertEquals(0, guard.secondsLocked("someone-new", "4.4.4.4", 0), "other addresses are unaffected");
    }
}
