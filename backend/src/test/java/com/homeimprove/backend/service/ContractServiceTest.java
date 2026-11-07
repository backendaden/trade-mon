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
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Contract creation, signing order and who may see what, with DocuSeal faked. */
class ContractServiceTest {

    private static final long CONTRACTOR = 2L;
    private static final long CUSTOMER = 5L;
    private static final long STRANGER = 9L;

    private ContractRepository contracts;
    private DocusealClient docuseal;
    private ContractService service;
    private final Map<Long, Contract> saved = new HashMap<>();

    @BeforeEach
    void setUp() {
        contracts = mock(ContractRepository.class);
        UserRepository users = mock(UserRepository.class);
        docuseal = mock(DocusealClient.class);

        User contractor = user(CONTRACTOR, "summit_roofing", "contractor", "roofs@example.com");
        User customer = user(CUSTOMER, "dana", "customer", null);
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

        when(docuseal.createSubmission(anyString(), anyString(), anyList())).thenReturn(
                new DocusealClient.CreatedSubmission(77L, Map.of(
                        "Contractor", "https://docuseal.com/s/contractor-slug",
                        "Customer", "https://docuseal.com/s/customer-slug")));

        service = new ContractService(contracts, users, mock(QuoteRepository.class), docuseal);
    }

    private static User user(long id, String username, String role, String email) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setRole(role);
        user.setEmail(email);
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

    private void signerStatus(Instant contractorSigned, Instant customerSigned) {
        when(docuseal.getSubmission(77L)).thenReturn(new DocusealClient.SubmissionStatus(
                customerSigned == null ? "pending" : "completed",
                Map.of("Contractor", new DocusealClient.SignerStatus(contractorSigned, null),
                        "Customer", new DocusealClient.SignerStatus(customerSigned, null)),
                List.of(new DocusealClient.Document("contract", "https://docuseal.com/file/signed.pdf")),
                "https://docuseal.com/file/audit.pdf"));
    }

    @Test
    void createSendsContractorFirstAndCleansTerms() {
        ContractResponse response = service.create(CONTRACTOR, request());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DocusealClient.Signer>> signers = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(docuseal).createSubmission(anyString(), html.capture(), signers.capture());

        assertEquals(List.of("Contractor", "Customer"), signers.getValue().stream().map(DocusealClient.Signer::role).toList());
        assertEquals("roofs@example.com", signers.getValue().get(0).email());
        assertTrue(html.getValue().contains("&lt;b&gt;and&lt;/b&gt;"), "typed text must be escaped");
        assertTrue(html.getValue().contains("$4,500.50"));

        assertEquals(List.of("Half paid at start.", "Balance on completion."), response.getTerms());
        assertEquals(Contract.AWAITING_CONTRACTOR, response.getStatus());
        assertTrue(response.isYourTurn());
        assertEquals("https://docuseal.com/s/contractor-slug", saved.get(100L).getContractorSigningUrl());
    }

    @Test
    void typedFieldTagsCannotAddSigningFields() {
        ContractRequest request = request();
        request.setDescription("<signature-field role=\"Customer\"></signature-field>");
        service.create(CONTRACTOR, request);

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(docuseal).createSubmission(anyString(), html.capture(), anyList());
        assertEquals(2, html.getValue().split("<signature-field ", -1).length - 1);
    }

    @Test
    void badInputIsRejectedBeforeDocusealIsCalled() {
        ContractRequest cost = request();
        cost.setCost("-5");
        assertThrows(IllegalArgumentException.class, () -> service.create(CONTRACTOR, cost));

        ContractRequest dates = request();
        dates.setEndDate("2026-10-01");
        assertThrows(IllegalArgumentException.class, () -> service.create(CONTRACTOR, dates));

        ContractRequest customer = request();
        customer.setCustomerUsername("nobody");
        assertThrows(IllegalArgumentException.class, () -> service.create(CONTRACTOR, customer));

        verify(docuseal, never()).createSubmission(anyString(), anyString(), anyList());
    }

    @Test
    void customerSignsOnlyAfterContractor() {
        service.create(CONTRACTOR, request());

        signerStatus(null, null);
        assertThrows(IllegalArgumentException.class, () -> service.signingUrl(100L, CUSTOMER));
        assertEquals("https://docuseal.com/s/contractor-slug", service.signingUrl(100L, CONTRACTOR));

        signerStatus(Instant.parse("2026-10-26T15:00:00Z"), null);
        assertEquals(Contract.AWAITING_CUSTOMER, service.get(100L, CUSTOMER).getStatus());
        assertEquals("https://docuseal.com/s/customer-slug", service.signingUrl(100L, CUSTOMER));
        assertThrows(IllegalArgumentException.class, () -> service.signingUrl(100L, CONTRACTOR));
        assertThrows(IllegalArgumentException.class, () -> service.signedFiles(100L, CUSTOMER));

        signerStatus(Instant.parse("2026-10-26T15:00:00Z"), Instant.parse("2026-10-26T16:00:00Z"));
        assertEquals(Contract.SIGNED, service.get(100L, CONTRACTOR).getStatus());
        assertEquals("https://docuseal.com/file/signed.pdf", service.signedFiles(100L, CUSTOMER).documents().get(0).url());
    }

    @Test
    void listShowsTheLatestStatusAndSurvivesDocusealBeingDown() {
        service.create(CONTRACTOR, request());
        when(contracts.findByCustomerIdOrderByIdDesc(CUSTOMER)).thenReturn(List.of(saved.get(100L)));

        signerStatus(Instant.parse("2026-10-26T15:00:00Z"), null);
        assertEquals(Contract.AWAITING_CUSTOMER, service.listFor(CUSTOMER).get(0).getStatus());

        when(docuseal.getSubmission(77L)).thenThrow(new IllegalStateException("Could not reach DocuSeal."));
        assertEquals(Contract.AWAITING_CUSTOMER, service.listFor(CUSTOMER).get(0).getStatus());
    }

    @Test
    void someoneElseCannotOpenTheContractOrItsSigningLink() {
        service.create(CONTRACTOR, request());

        assertThrows(ContractService.NotAPartyException.class, () -> service.get(100L, STRANGER));
        assertThrows(ContractService.NotAPartyException.class, () -> service.signingUrl(100L, STRANGER));
        assertThrows(ContractService.NotAPartyException.class, () -> service.signedFiles(100L, STRANGER));
    }
}
