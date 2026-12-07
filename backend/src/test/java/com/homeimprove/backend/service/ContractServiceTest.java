package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Contract;
import com.homeimprove.backend.model.ContractResponse;
import com.homeimprove.backend.model.Quote;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.ContractRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Building a contract from an accepted quote, signing (any order) and who may see what. */
class ContractServiceTest {

    private static final long CONTRACTOR = 2L;
    private static final long CUSTOMER = 5L;
    private static final long STRANGER = 9L;

    private ContractRepository contracts;
    private ContractService service;
    private DocusealClient docuseal;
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

        when(contracts.save(any(Contract.class))).thenAnswer(call -> {
            Contract contract = call.getArgument(0);
            if (contract.getId() == null) contract.setId(100L);
            saved.put(contract.getId(), contract);
            return contract;
        });
        when(contracts.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(saved.get(call.<Long>getArgument(0))));
        when(contracts.findForSigning(anyLong())).thenAnswer(call -> Optional.ofNullable(saved.get(call.<Long>getArgument(0))));
        when(contracts.findByQuoteId(anyLong())).thenReturn(Optional.empty());

        docuseal = mock(DocusealClient.class);
        when(docuseal.isConfigured()).thenReturn(false);
        service = new ContractService(contracts, users, docuseal);
    }

    private void useDocuseal() {
        when(docuseal.isConfigured()).thenReturn(true);
        when(docuseal.createSubmission(anyString(), anyString(), anyList())).thenReturn(
                new DocusealClient.CreatedSubmission(555L, Map.of(
                        ContractDocument.CONTRACTOR_ROLE, "https://docuseal.test/s/contractor",
                        ContractDocument.CUSTOMER_ROLE, "https://docuseal.test/s/customer")));
    }

    private void docusealReports(String status, Instant contractorDone, Instant customerDone) {
        when(docuseal.getSubmission(555L)).thenReturn(new DocusealClient.SubmissionStatus(status, Map.of(
                ContractDocument.CONTRACTOR_ROLE, new DocusealClient.SignerStatus(contractorDone, null),
                ContractDocument.CUSTOMER_ROLE, new DocusealClient.SignerStatus(customerDone, null)),
                List.of(new DocusealClient.Document("contract", "https://docuseal.test/file.pdf")),
                "https://docuseal.test/audit.pdf"));
    }

    private static User user(long id, String username, String role, String name) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setRole(role);
        user.setFullName(name);
        return user;
    }

    /** A valid accepted quote between the contractor and the customer. */
    private static Quote quote() {
        Quote quote = new Quote();
        quote.setId(7L);
        quote.setContractorId(CONTRACTOR);
        quote.setCustomerId(CUSTOMER);
        quote.setJobTitle("Back roof repair");
        quote.setDescription("Replace missing shingles <b>and</b> reseal the chimney flashing.");
        quote.setPrice(new BigDecimal("4500.50"));
        quote.setStartDate(LocalDate.parse("2026-11-02"));
        quote.setEstimatedDays(4);
        quote.setTerms("Half paid at start.\n\n  Balance on completion.  ");
        return quote;
    }

    @Test
    void buildsContractFromAcceptedQuoteDerivingEndDateAndCostAndNames() {
        ContractResponse created = service.createFromQuote(quote());

        assertNotNull(created);
        Contract stored = saved.get(100L);
        assertEquals(new BigDecimal("4500.50"), stored.getCost());
        assertEquals(LocalDate.parse("2026-11-06"), stored.getEndDate());  // start + estimatedDays
        assertEquals(Long.valueOf(7L), stored.getQuoteId());
        assertEquals("Taylor Smith", stored.getContractorName());  // from the account
        assertEquals("Dana Reyes", stored.getCustomerName());
        assertEquals(List.of("Half paid at start.", "Balance on completion."), created.getTerms());
        assertEquals(Contract.AWAITING_CONTRACTOR, stored.getStatus());
        assertTrue(created.isYourTurn());
    }

    @Test
    void quoteWithoutTermsMakesNoContract() {
        Quote quote = quote();
        quote.setTerms(null);
        assertNull(service.createFromQuote(quote));
        verify(contracts, never()).save(any());
    }

    @Test
    void signingRequiresTheSignersAccountNameAndAgreement() {
        service.createFromQuote(quote());
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Summit Roofing", true));
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, " ", true));
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Taylor Smith", false));
        assertThrows(ContractService.NotAPartyException.class, () -> service.sign(100L, STRANGER, "Taylor Smith", true));
        assertThrows(ContractService.NotAPartyException.class, () -> service.get(100L, STRANGER));
        assertNull(service.get(100L, CONTRACTOR).getContractorSignedAt());
        verify(contracts, times(1)).save(any());
    }

    @Test
    void eitherPartyMaySignInAnyOrderButOnlyOnce() {
        service.createFromQuote(quote());
        // The customer can sign before the contractor; it just waits on the contractor after.
        ContractResponse afterCustomer = service.sign(100L, CUSTOMER, "Dana Reyes", true);
        assertEquals(Contract.AWAITING_CONTRACTOR, afterCustomer.getStatus());
        assertNotNull(afterCustomer.getCustomerSignedAt());
        assertFalse(afterCustomer.isYourTurn());
        // Signing twice is rejected.
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CUSTOMER, "Dana Reyes", true));
        // Contractor signs second, which completes it.
        ContractResponse done = service.sign(100L, CONTRACTOR, "  TAYLOR Smith  ", true);
        ContractResponse reopened = service.get(100L, CUSTOMER);
        assertEquals("TAYLOR Smith", reopened.getContractorSignature());
        assertEquals(done.getContractorSignedAt(), reopened.getContractorSignedAt());
        assertEquals("Dana Reyes", reopened.getCustomerSignature());
        assertNotNull(reopened.getCustomerSignedAt());
        assertEquals(Contract.SIGNED, reopened.getStatus());
        assertFalse(reopened.isYourTurn());
    }

    @Test
    void bothPartiesCanRetrieveACompletedSignedContract() {
        service.createFromQuote(quote());
        service.sign(100L, CONTRACTOR, "Taylor Smith", true);
        service.sign(100L, CUSTOMER, "Dana Reyes", true);

        ContractResponse asContractor = service.get(100L, CONTRACTOR);
        ContractResponse asCustomer = service.get(100L, CUSTOMER);

        assertEquals(Contract.SIGNED, asContractor.getStatus());
        assertEquals(Contract.SIGNED, asCustomer.getStatus());
        assertEquals("Taylor Smith", asCustomer.getContractorSignature());
        assertEquals("Dana Reyes", asContractor.getCustomerSignature());
        assertNotNull(asContractor.getContractorSignedAt());
        assertNotNull(asCustomer.getCustomerSignedAt());
        assertFalse(asContractor.isYourTurn());
        assertFalse(asCustomer.isYourTurn());
        assertThrows(ContractService.NotAPartyException.class, () -> service.get(100L, STRANGER));
    }

    @Test
    void withoutAKeyContractsUseTypedSigningAndNeverCallDocuseal() {
        ContractResponse created = service.createFromQuote(quote());
        assertEquals("typed", created.getSigningMethod());
        assertThrows(IllegalArgumentException.class, () -> service.signingUrl(100L, CONTRACTOR));
        verify(docuseal, never()).createSubmission(any(), any(), any());
        verify(docuseal, never()).getSubmission(anyLong());
    }

    @Test
    void withAKeyContractsGoToDocusealAndEitherPartyMayGetTheirLink() {
        useDocuseal();
        docusealReports("pending", null, null);
        ContractResponse created = service.createFromQuote(quote());
        assertEquals("docuseal", created.getSigningMethod());
        assertEquals(555L, saved.get(100L).getDocusealSubmissionId());

        // Either party can get their signing link from the start; order is not enforced.
        assertEquals("https://docuseal.test/s/contractor", service.signingUrl(100L, CONTRACTOR));
        assertEquals("https://docuseal.test/s/customer", service.signingUrl(100L, CUSTOMER));
        assertThrows(ContractService.NotAPartyException.class, () -> service.signingUrl(100L, STRANGER));
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Taylor Smith", true));

        docusealReports("pending", Instant.parse("2026-11-16T10:00:00Z"), null);
        assertEquals(Contract.AWAITING_CUSTOMER, service.get(100L, CUSTOMER).getStatus());
        assertEquals("https://docuseal.test/s/customer", service.signingUrl(100L, CUSTOMER));
        // The contractor has now signed, so their link is no longer offered.
        assertThrows(IllegalArgumentException.class, () -> service.signingUrl(100L, CONTRACTOR));
        assertThrows(IllegalArgumentException.class, () -> service.signedFiles(100L, CUSTOMER));

        docusealReports("completed", Instant.parse("2026-11-16T10:00:00Z"), Instant.parse("2026-11-16T11:00:00Z"));
        assertEquals(Contract.SIGNED, service.get(100L, CONTRACTOR).getStatus());
        ContractService.SignedFiles files = service.signedFiles(100L, CUSTOMER);
        assertEquals("https://docuseal.test/audit.pdf", files.auditLogUrl());
        assertEquals(1, files.documents().size());
    }

    @Test
    void docusealFailureSavesNothing() {
        when(docuseal.isConfigured()).thenReturn(true);
        when(docuseal.createSubmission(anyString(), anyString(), anyList()))
                .thenThrow(new IllegalStateException("DocuSeal did not accept the API key."));
        assertThrows(IllegalStateException.class, () -> service.createFromQuote(quote()));
        verify(contracts, never()).save(any());
    }

    @Test
    void declinedContractCannotBeSigned() {
        service.createFromQuote(quote());
        service.decline(100L, CONTRACTOR);
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Taylor Smith", true));
    }
}
