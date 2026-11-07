package com.homeimprove.backend;

import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.ContractService;
import com.homeimprove.backend.service.ContractService.Draft;
import com.homeimprove.backend.service.ContractService.Signing;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class ContractSigningTest {
    @Autowired ContractService contracts;
    @Autowired UserRepository users;
    private User owner;
    private User contractor;
    private long id;
    private final Signing valid = new Signing("Alex Rivera", true);

    private User account(String role) {
        User user = new User();
        user.setUsername(UUID.randomUUID().toString());
        user.setPassword("test-only");
        user.setRole(role);
        user.setFullName("Alex Rivera");
        return users.saveAndFlush(user);
    }

    @BeforeEach
    void createContract() {
        owner = account("customer");
        contractor = account("contractor");
        LocalDate start = LocalDate.of(2026, 11, 10);
        id = contracts.create(contractor.getId(), new Draft("Repair", owner.getUsername(), owner.getFullName(),
                "Builder", "Repair project steps", new BigDecimal("150.00"), start, start, "Complete the repair."));
    }

    @Test
    void signsOnceAndReloadsTheReceiptForBothParties() {
        assertEquals("Unsigned", contracts.list(owner.getId()).getFirst().status());
        var signed = contracts.sign(owner.getId(), id, new Signing("  Alex Rivera  ", true));
        assertEquals("Signed", signed.status());
        assertEquals("Alex Rivera", signed.signatureName());
        assertNotNull(signed.signedAt());
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> contracts.sign(owner.getId(), id, valid)).getStatusCode().value());
        assertEquals(signed, contracts.list(owner.getId()).getFirst());
        assertEquals(signed, contracts.list(contractor.getId()).getFirst());
    }

    @Test
    void requiresTheOwningCustomerEvenWhenAnotherAccountHasTheSameName() {
        User other = account("customer");
        assertTrue(contracts.list(other.getId()).isEmpty());
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> contracts.sign(null, id, valid)).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> contracts.sign(other.getId(), id, valid)).getStatusCode().value());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> contracts.sign(contractor.getId(), id, valid)).getStatusCode().value());
        assertEquals("Unsigned", contracts.list(owner.getId()).getFirst().status());
    }

    @Test
    void rejectsMissingConsentAndInvalidNamesWithoutRecordingASignature() {
        for (var invalid : new Signing[]{new Signing(null, true), new Signing(" ", true),
                new Signing("Someone Else", true), new Signing("Alex Rivera", false),
                new Signing("Alex Rivera", null)}) {
            assertThrows(IllegalArgumentException.class, () -> contracts.sign(owner.getId(), id, invalid));
        }
        var unchanged = contracts.list(owner.getId()).getFirst();
        assertEquals("Unsigned", unchanged.status());
        assertNull(unchanged.signatureName());
        assertNull(unchanged.signedAt());
    }
}
