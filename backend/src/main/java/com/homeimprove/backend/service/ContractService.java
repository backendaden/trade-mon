package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Contract;
import com.homeimprove.backend.model.ContractResponse;
import com.homeimprove.backend.model.Quote;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.ContractRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Contracts between a contractor and a customer. Either party may sign in any
 * order; the contract is fully signed once both have.
 *
 * When DOCUSEAL_API_KEY is set, each new contract is sent to DocuSeal and both
 * parties sign in DocuSeal's form; the signed PDF and audit trail come from
 * DocuSeal. Signing status lives there, so a contract still waiting on a
 * signature is re-checked each time someone opens it (DocuSeal webhooks can't
 * reach a backend on localhost). Without a key, each party signs by typing the
 * full name on their account, so the app still works for anyone without one.
 *
 * Bad input is an IllegalArgumentException (400). A person who is not one of
 * the two parties gets NotAPartyException (403). DocuSeal problems arrive as
 * IllegalStateException with a message ready to show (502).
 */
@Service
public class ContractService {

    public static class NotAPartyException extends RuntimeException {
        public NotAPartyException(String message) {
            super(message);
        }
    }

    public record SignedFiles(List<DocusealClient.Document> documents, String auditLogUrl) {
    }

    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\n\\r\\t]]");

    private final ContractRepository contractRepository;
    private final UserRepository userRepository;
    private final DocusealClient docuseal;

    public ContractService(ContractRepository contractRepository, UserRepository userRepository,
                           DocusealClient docuseal) {
        this.contractRepository = contractRepository;
        this.userRepository = userRepository;
        this.docuseal = docuseal;
    }

    /**
     * Builds and sends the contract for an accepted quote. The quote already
     * carries the project, price, dates and terms; both parties' names come from
     * their accounts. Returns null for a quote saved before terms existed (no
     * terms to contract on), and no-ops if a contract for this quote already
     * exists. Called from QuoteService.accept inside its transaction, so a
     * DocuSeal failure rolls the acceptance back.
     */
    @Transactional
    public ContractResponse createFromQuote(Quote quote) {
        if (quote == null || trim(quote.getTerms()) == null) {
            return null;
        }
        if (quote.getId() != null) {
            Optional<Contract> existing = contractRepository.findByQuoteId(quote.getId());
            if (existing.isPresent()) {
                return toResponse(existing.get(), quote.getContractorId());
            }
        }

        User contractor = requireUser(quote.getContractorId(), "contractor",
                "The contractor on this quote no longer exists.");
        User customer = requireUser(quote.getCustomerId(), "customer",
                "The customer on this quote no longer exists.");

        Contract contract = new Contract();
        contract.setContractorId(contractor.getId());
        contract.setCustomerId(customer.getId());
        contract.setQuoteId(quote.getId());
        contract.setProjectName(requireText(quote.getJobTitle(), 100, "Project name"));
        contract.setContractorName(nameFor(contractor));
        contract.setCustomerName(nameFor(customer));
        contract.setDescription(requireText(quote.getDescription(), 2000, "Work description"));
        contract.setCost(quote.getPrice());

        LocalDate start = quote.getStartDate() == null ? LocalDate.now() : quote.getStartDate();
        int days = quote.getEstimatedDays() == null ? 1 : quote.getEstimatedDays();
        contract.setStartDate(start);
        contract.setEndDate(start.plusDays(days));
        contract.setTerms(requireTerms(quote.getTerms()));
        contract.setStatus(Contract.AWAITING_CONTRACTOR);

        return persist(contract, contractor, customer);
    }

    /** Sends the built contract to DocuSeal when configured, then saves it. */
    private ContractResponse persist(Contract contract, User contractor, User customer) {
        if (docuseal.isConfigured()) {
            // Send to DocuSeal before saving, so a failure there leaves no half-made contract behind.
            DocusealClient.CreatedSubmission sent = docuseal.createSubmission(
                    ContractDocument.title(contract),
                    ContractDocument.html(contract),
                    List.of(
                            new DocusealClient.Signer(ContractDocument.CONTRACTOR_ROLE, contract.getContractorName(),
                                    contractor.getEmail(), "user-" + contractor.getId()),
                            new DocusealClient.Signer(ContractDocument.CUSTOMER_ROLE, contract.getCustomerName(),
                                    customer.getEmail(), "user-" + customer.getId())));
            contract.setDocusealSubmissionId(sent.id());
            contract.setContractorSigningUrl(sent.signingUrlsByRole().get(ContractDocument.CONTRACTOR_ROLE));
            contract.setCustomerSigningUrl(sent.signingUrlsByRole().get(ContractDocument.CUSTOMER_ROLE));
        }

        Contract saved = contractRepository.save(contract);
        return toResponse(saved, contractor.getId());
    }

    /** The name shown on the contract: the account's full name, or the username if it has none. */
    private static String nameFor(User user) {
        String name = trim(user.getFullName());
        return name != null ? name : user.getUsername();
    }

    public List<ContractResponse> listFor(Long userId) {
        User user = requireUser(userId, null, "Log in to see your contracts.");
        List<Contract> contracts = "contractor".equalsIgnoreCase(user.getRole())
                ? contractRepository.findByContractorIdOrderByIdDesc(user.getId())
                : contractRepository.findByCustomerIdOrderByIdDesc(user.getId());

        // If DocuSeal can't be reached, show the last known status instead of failing the whole list.
        List<ContractResponse> responses = new ArrayList<>();
        for (Contract contract : contracts) {
            try {
                refresh(contract);
            } catch (IllegalStateException e) {
                // Keep the stored status.
            }
            responses.add(toResponse(contract, user.getId()));
        }
        return responses;
    }

    public ContractResponse get(Long contractId, Long userId) {
        Contract contract = requireParty(contractId, userId);
        refresh(contract);
        return toResponse(contract, userId);
    }

    /** The DocuSeal signing link for the person asking, only when it is their turn. */
    public String signingUrl(Long contractId, Long userId) {
        Contract contract = requireParty(contractId, userId);
        if (!contract.usesDocuseal()) {
            throw new IllegalArgumentException("This contract is signed by typing your name, not through DocuSeal.");
        }
        refresh(contract);
        if (Contract.SIGNED.equals(contract.getStatus())) {
            throw new IllegalArgumentException("This contract is already signed by both of you.");
        }
        if (Contract.DECLINED.equals(contract.getStatus())) {
            throw new IllegalArgumentException("This contract was declined, so it can't be signed. Create a new one.");
        }
        if (!isTurnOf(contract, userId)) {
            throw new IllegalArgumentException("You have already signed this contract. It is waiting for the other party to sign.");
        }
        return Objects.equals(contract.getContractorId(), userId)
                ? contract.getContractorSigningUrl()
                : contract.getCustomerSigningUrl();
    }

    /** Links to DocuSeal's signed PDF and audit trail, once both have signed. */
    public SignedFiles signedFiles(Long contractId, Long userId) {
        Contract contract = requireParty(contractId, userId);
        if (!contract.usesDocuseal()) {
            throw new IllegalArgumentException("This contract was signed by typed name, so there is no DocuSeal PDF.");
        }
        refresh(contract);
        if (!Contract.SIGNED.equals(contract.getStatus())) {
            throw new IllegalArgumentException("The signed copy is ready once both of you have signed.");
        }
        DocusealClient.SubmissionStatus status = docuseal.getSubmission(contract.getDocusealSubmissionId());
        return new SignedFiles(status.documents(), status.auditLogUrl());
    }

    @Transactional
    public ContractResponse sign(Long contractId, Long userId, String fullName, boolean agreed) {
        Contract contract = requireTurn(contractId, userId);
        if (contract.usesDocuseal()) {
            throw new IllegalArgumentException("This contract is signed in the DocuSeal form. Reload the page to open it.");
        }
        if (!agreed) {
            throw new IllegalArgumentException("Agree to the contract terms before signing.");
        }
        String signature = requireText(fullName, 100, "Full name");
        User signer = requireUser(userId, null, "Log in to sign.");
        String accountName = trim(signer.getFullName());
        if (accountName == null) {
            throw new IllegalArgumentException("Add your full name to your profile before signing.");
        }
        if (!signature.equalsIgnoreCase(accountName)) {
            throw new IllegalArgumentException("Enter the full name on your account.");
        }

        if (userId.equals(contract.getContractorId())) {
            contract.setContractorSignature(signature);
            contract.setContractorSignedAt(Instant.now());
        } else {
            contract.setCustomerSignature(signature);
            contract.setCustomerSignedAt(Instant.now());
        }
        contract.setStatus(statusFromSignatures(contract));
        return toResponse(contractRepository.save(contract), userId);
    }

    /** The status that matches who has signed. Either party may sign in any order. */
    private static String statusFromSignatures(Contract contract) {
        boolean contractorSigned = contract.getContractorSignedAt() != null;
        boolean customerSigned = contract.getCustomerSignedAt() != null;
        if (contractorSigned && customerSigned) return Contract.SIGNED;
        if (contractorSigned) return Contract.AWAITING_CUSTOMER;
        return Contract.AWAITING_CONTRACTOR;  // nobody yet, or only the customer so far: still waiting on the contractor
    }

    @Transactional
    public ContractResponse decline(Long contractId, Long userId) {
        Contract contract = requireTurn(contractId, userId);
        contract.setStatus(Contract.DECLINED);
        return toResponse(contractRepository.save(contract), userId);
    }

    /** Brings a DocuSeal contract's status up to date. Typed-name contracts are always current. */
    private void refresh(Contract contract) {
        boolean finished = Contract.SIGNED.equals(contract.getStatus()) || Contract.DECLINED.equals(contract.getStatus());
        if (finished || !contract.usesDocuseal()) {
            return;
        }

        DocusealClient.SubmissionStatus status = docuseal.getSubmission(contract.getDocusealSubmissionId());
        Map<String, DocusealClient.SignerStatus> signers = status.signersByRole();
        DocusealClient.SignerStatus contractor = signers.get(ContractDocument.CONTRACTOR_ROLE);
        DocusealClient.SignerStatus customer = signers.get(ContractDocument.CUSTOMER_ROLE);

        contract.setContractorSignedAt(contractor == null ? null : contractor.completedAt());
        contract.setCustomerSignedAt(customer == null ? null : customer.completedAt());

        boolean declined = "declined".equals(status.status())
                || (contractor != null && contractor.declinedAt() != null)
                || (customer != null && customer.declinedAt() != null);
        if (declined) {
            contract.setStatus(Contract.DECLINED);
        } else if (contract.getContractorSignedAt() != null && contract.getCustomerSignedAt() != null) {
            contract.setStatus(Contract.SIGNED);
        } else if (contract.getContractorSignedAt() != null) {
            contract.setStatus(Contract.AWAITING_CUSTOMER);
        } else {
            contract.setStatus(Contract.AWAITING_CONTRACTOR);
        }
        contractRepository.save(contract);
    }

    private Contract requireParty(Long contractId, Long userId) {
        Contract contract = contractRepository.findById(contractId)
                .orElseThrow(() -> new NoSuchElementException("That contract no longer exists."));
        checkParty(contract, userId);
        return contract;
    }

    private Contract requireTurn(Long contractId, Long userId) {
        Contract contract = contractRepository.findForSigning(contractId)
                .orElseThrow(() -> new NoSuchElementException("That contract no longer exists."));
        checkParty(contract, userId);
        if (!isTurnOf(contract, userId)) {
            throw new IllegalArgumentException("This contract is no longer awaiting your signature.");
        }
        return contract;
    }

    private ContractResponse toResponse(Contract contract, Long viewerId) {
        String contractorUsername = userRepository.findById(contract.getContractorId())
                .map(User::getUsername).orElse("Unknown contractor");
        String customerUsername = userRepository.findById(contract.getCustomerId())
                .map(User::getUsername).orElse("Unknown customer");
        return ContractResponse.from(contract, contractorUsername, customerUsername, isTurnOf(contract, viewerId));
    }

    /** A party may sign while the contract is open and they have not signed yet. Order does not matter. */
    private static boolean isTurnOf(Contract contract, Long userId) {
        if (Contract.SIGNED.equals(contract.getStatus()) || Contract.DECLINED.equals(contract.getStatus())) {
            return false;
        }
        if (Objects.equals(contract.getContractorId(), userId)) {
            return contract.getContractorSignedAt() == null;
        }
        if (Objects.equals(contract.getCustomerId(), userId)) {
            return contract.getCustomerSignedAt() == null;
        }
        return false;
    }

    private static void checkParty(Contract contract, Long userId) {
        if (!Objects.equals(contract.getContractorId(), userId) && !Objects.equals(contract.getCustomerId(), userId)) {
            throw new NotAPartyException("Only the contractor and the customer on this contract can open it.");
        }
    }

    private User requireUser(Long id, String role, String missingMessage) {
        if (id == null) {
            throw new IllegalArgumentException(missingMessage);
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("That account no longer exists. Log in again."));
        if (role != null && !role.equalsIgnoreCase(user.getRole())) {
            throw new IllegalArgumentException(missingMessage);
        }
        return user;
    }

    private static String requireText(String value, int max, String label) {
        String text = trim(value);
        if (text == null) {
            throw new IllegalArgumentException("Enter the " + label.toLowerCase() + ".");
        }
        if (CONTROL_CHARS.matcher(text).find()) {
            throw new IllegalArgumentException(label + " has characters that can't be printed. Retype it and try again.");
        }
        if (text.length() > max) {
            throw new IllegalArgumentException(label + " can be at most " + max + " characters.");
        }
        return text;
    }

    private static String requireTerms(String value) {
        String text = requireText(value, 4000, "Contract terms");
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
        if (lines.size() > 30) {
            throw new IllegalArgumentException("Keep the contract to 30 terms or fewer.");
        }
        return String.join("\n", lines);
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
