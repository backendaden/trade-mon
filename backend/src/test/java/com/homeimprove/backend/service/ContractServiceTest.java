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

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Contract creation, signing order and who may see what. */
@org.junit.jupiter.api.Tag("e-signatures")
class ContractServiceTest {

    private static final long CONTRACTOR = 2L;
    private static final long CUSTOMER = 5L;
    private static final long STRANGER = 9L;

    private ContractRepository contracts;
    private ContractService service;
    private QuoteRepository quotes;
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
        docuseal = mock(DocusealClient.class);
        when(docuseal.isConfigured()).thenReturn(false);
        quotes = mock(QuoteRepository.class);
        service = new ContractService(contracts, users, quotes, docuseal);
    }

    private DocusealClient docuseal;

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
    void linkedContractKeepsQuoteTotalAndRejectsAddedMaterials() {
        var quote = new com.homeimprove.backend.model.Quote();quote.setId(7L);
        quote.setContractorId(CONTRACTOR);quote.setCustomerId(CUSTOMER);
        quote.setPrice(new java.math.BigDecimal("4500.50"));
        when(quotes.findById(7L)).thenReturn(Optional.of(quote));
        var request = request();request.setQuoteId(7L);request.setCost("4600.50");
        var error=assertThrows(IllegalArgumentException.class,()->service.create(CONTRACTOR,request));
        assertTrue(error.getMessage().contains("already includes labor and materials"));
        verify(contracts,never()).save(any());
        request.setCost("4500.50");
        assertEquals(quote.getPrice(),service.create(CONTRACTOR,request).getCost());
        assertEquals(quote.getPrice(),saved.get(100L).getCost());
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
    void customerNameMustMatchTheCustomersAccount() {
        ContractRequest wrong = request();
        wrong.setCustomerName("Dana Smith");
        assertThrows(IllegalArgumentException.class, () -> service.create(CONTRACTOR, wrong));

        ContractRequest firstOnly = request();
        firstOnly.setCustomerName("Dana");
        assertThrows(IllegalArgumentException.class, () -> service.create(CONTRACTOR, firstOnly));
        verify(contracts, never()).save(any());

        ContractRequest looseSpelling = request();
        looseSpelling.setCustomerName("  dana   REYES ");
        assertEquals("Dana Reyes", service.create(CONTRACTOR, looseSpelling).getCustomerName());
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
    void withoutAKeyContractsUseTypedSigningAndNeverCallDocuseal() {
        ContractResponse created = service.create(CONTRACTOR, request());
        assertEquals("typed", created.getSigningMethod());
        assertThrows(IllegalArgumentException.class, () -> service.signingUrl(100L, CONTRACTOR));
        verify(docuseal, never()).createSubmission(any(), any(), any());
        verify(docuseal, never()).getSubmission(anyLong());
    }

    @Test
    void withAKeyContractsGoToDocusealAndLinksGoOnlyToWhoseTurnItIs() {
        useDocuseal();
        docusealReports("pending", null, null);
        ContractResponse created = service.create(CONTRACTOR, request());
        assertEquals("docuseal", created.getSigningMethod());
        assertEquals(555L, saved.get(100L).getDocusealSubmissionId());

        assertEquals("https://docuseal.test/s/contractor", service.signingUrl(100L, CONTRACTOR));
        assertThrows(IllegalArgumentException.class, () -> service.signingUrl(100L, CUSTOMER));
        assertThrows(ContractService.NotAPartyException.class, () -> service.signingUrl(100L, STRANGER));
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Taylor Smith", true));

        docusealReports("pending", Instant.parse("2026-11-16T10:00:00Z"), null);
        assertEquals(Contract.AWAITING_CUSTOMER, service.get(100L, CUSTOMER).getStatus());
        assertEquals("https://docuseal.test/s/customer", service.signingUrl(100L, CUSTOMER));
        assertThrows(IllegalArgumentException.class, () -> service.signingUrl(100L, CONTRACTOR));
        assertThrows(IllegalArgumentException.class, () -> service.signedFiles(100L, CUSTOMER));

        docusealReports("completed", Instant.parse("2026-11-16T10:00:00Z"), Instant.parse("2026-11-16T11:00:00Z"));
        assertEquals(Contract.SIGNED, service.get(100L, CONTRACTOR).getStatus());
        ContractService.SignedFiles files = service.signedFiles(100L, CUSTOMER);
        assertEquals("https://docuseal.test/audit.pdf", files.auditLogUrl());
        assertEquals(1, files.documents().size());
    }

    @Test
    void docusealFailureOnCreateSavesNothing() {
        when(docuseal.isConfigured()).thenReturn(true);
        when(docuseal.createSubmission(anyString(), anyString(), anyList()))
                .thenThrow(new IllegalStateException("DocuSeal did not accept the API key."));
        assertThrows(IllegalStateException.class, () -> service.create(CONTRACTOR, request()));
        verify(contracts, never()).save(any());
    }

    @Test
    void declinedContractCannotBeSigned() {
        service.create(CONTRACTOR, request());
        service.decline(100L, CONTRACTOR);
        assertThrows(IllegalArgumentException.class, () -> service.sign(100L, CONTRACTOR, "Taylor Smith", true));
    }

    @Test
    void bothPartiesCanRetrieveTheSameCompletedTypedContract() {
        service.create(CONTRACTOR, request());
        service.sign(100L, CONTRACTOR, "Taylor Smith", true);
        service.sign(100L, CUSTOMER, "Dana Reyes", true);
        for (long party : List.of(CONTRACTOR, CUSTOMER)) {
            ContractResponse reopened = service.get(100L, party);
            assertEquals(Contract.SIGNED, reopened.getStatus());
            assertEquals("Taylor Smith", reopened.getContractorSignature());
            assertEquals("Dana Reyes", reopened.getCustomerSignature());
            assertNotNull(reopened.getContractorSignedAt());
            assertNotNull(reopened.getCustomerSignedAt());
            assertEquals(request().getDescription(), reopened.getDescription());
            assertFalse(reopened.isYourTurn());
        }
        assertThrows(ContractService.NotAPartyException.class, () -> service.get(100L, STRANGER));
    }

    @Test
    void bothPartiesCanRetrieveCompletedDocusealFilesButOutsidersCannot() {
        useDocuseal();
        service.create(CONTRACTOR, request());
        docusealReports("completed", Instant.parse("2026-11-16T10:00:00Z"), Instant.parse("2026-11-16T11:00:00Z"));
        for (long party : List.of(CONTRACTOR, CUSTOMER)) {
            assertEquals(Contract.SIGNED, service.get(100L, party).getStatus());
            var files = service.signedFiles(100L, party);
            assertEquals("https://docuseal.test/file.pdf", files.documents().getFirst().url());
            assertEquals("https://docuseal.test/audit.pdf", files.auditLogUrl());
        }
        assertThrows(ContractService.NotAPartyException.class, () -> service.signedFiles(100L, STRANGER));
    }
}
