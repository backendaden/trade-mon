package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Contract;
import com.homeimprove.backend.model.ContractRequest;
import com.homeimprove.backend.model.ContractResponse;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.ContractRepository;
import com.homeimprove.backend.repository.QuoteRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Contract creation, signing order and who may see what. */
class ContractServiceTest {

    private static final long CONTRACTOR = 2L;
    private static final long CUSTOMER = 5L;
    private static final long STRANGER = 9L;

    private ContractRepository contracts;
    private ContractService service;
    private final Map<Long, Contract> saved = new HashMap<>();

    @BeforeEach
    void setUp() {
        contracts = mock(ContractRepository.class);
        UserRepository users = mock(UserRepository.class);

        User contractor = user(CONTRACTOR, "summit_roofing", "contractor", "Taylor Smith");
        User customer = user(CUSTOMER, "dana", "customer", "Dana Reyes");
        when(users.findById(CONTRACTOR)).thenReturn(Optional.of(contractor));
        when(users.findById(CUSTOMER)).thenReturn(Optional.of(customer));
        when(users.findById(STRANGER)).thenReturn(Optional.of(user(STRANGER, "other", "customer", null)));
        when(users.findByUsernameIgnoreCase("Dana")).thenReturn(Optional.of(customer));

        when(contracts.save(any(Contract.class))).thenAnswer(call -> {
            Contract contract = call.getArgument(0);
            if (contract.getId() == null) contract.setId(100L);
            saved.put(contract.getId(), contract);
            return contract;
        });
        when(contracts.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(saved.get(call.<Long>getArgument(0))));

        when(contracts.findForSigning(anyLong())).thenAnswer(call -> Optional.ofNullable(saved.get(call.<Long>getArgument(0))));
        service = new ContractService(contracts, users, mock(QuoteRepository.class));
    }

    private static User user(long id, String username, String role, String name) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setRole(role);
        user.setFullName(name);
        return user;
    }

    private static ContractRequest request() {
        ContractRequest request = new ContractRequest();
        request.setCustomerUsername("Dana");
        request.setProjectName("Back roof repair");
        request.setContractorName("Summit Roofing");
        request.setCustomerName("Dana Reyes");
        request.setDescription("Replace missing shingles <b>and</b> reseal the chimney flashing.");
        request.setCost("4500.50");
        request.setStartDate("2026-11-02");
        request.setEndDate("2026-11-06");
        request.setTerms("Half paid at start.\n\n  Balance on completion.  ");
        return request;
    }

    @Test
    void rejectsInvalidContractFields() {
        ContractRequest cost = request();
        cost.setCost("-5");
        assertThrows(IllegalArgumentException.class, () -> service.create(CONTRACTOR, cost));

        ContractRequest dates = request();
        dates.setEndDate("2026-10-01");
        assertThrows(IllegalArgumentException.class, () -> service.create(CONTRACTOR, dates));

        ContractRequest customer = request();
        customer.setCustomerUsername("nobody");
        assertThrows(IllegalArgumentException.class, () -> service.create(CONTRACTOR, customer));

        verify(contracts, never()).save(any());
    }

    @Test
    void validatesBeforeSavingAndUsesAccountName() {
        ContractResponse created = service.create(CONTRACTOR, request());
        assertEquals(List.of("Half paid at start.", "Balance on completion."), created.getTerms());
        assertTrue(created.isYourTurn());
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Summit Roofing", true));
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, " ", true));
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Taylor Smith", false));
        assertThrows(ContractService.NotAPartyException.class, () -> service.sign(100L, STRANGER, "Taylor Smith", true));
        assertThrows(ContractService.NotAPartyException.class, () -> service.get(100L, STRANGER));
        assertNull(service.get(100L, CONTRACTOR).getContractorSignedAt());
        verify(contracts, times(1)).save(any());
    }

    @Test
    void savesBothSignaturesOnceInOrder() {
        service.create(CONTRACTOR, request());
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CUSTOMER, "Dana Reyes", true));
        ContractResponse first = service.sign(100L, CONTRACTOR, "  TAYLOR Smith  ", true);
        assertEquals(Contract.AWAITING_CUSTOMER, first.getStatus());
        assertNotNull(first.getContractorSignedAt());
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Taylor Smith", true));
        service.sign(100L, CUSTOMER, "Dana Reyes", true);
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CUSTOMER, "Dana Reyes", true));
        ContractResponse reopened = service.get(100L, CUSTOMER);
        assertEquals("TAYLOR Smith", reopened.getContractorSignature());
        assertEquals(first.getContractorSignedAt(), reopened.getContractorSignedAt());
        assertEquals("Dana Reyes", reopened.getCustomerSignature());
        assertNotNull(reopened.getCustomerSignedAt());
        assertEquals(Contract.SIGNED, reopened.getStatus());
        assertFalse(reopened.isYourTurn());
    }

    @Test
    void declinedContractCannotBeSigned() {
        service.create(CONTRACTOR, request());
        service.decline(100L, CONTRACTOR);
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Taylor Smith", true));
    }
}
