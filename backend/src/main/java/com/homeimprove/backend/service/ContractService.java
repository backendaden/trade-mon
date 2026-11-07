package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Contract;
import com.homeimprove.backend.model.ContractRequest;
import com.homeimprove.backend.model.ContractResponse;
import com.homeimprove.backend.model.Quote;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.ContractRepository;
import com.homeimprove.backend.repository.QuoteRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Contracts between a contractor and a customer, signed through DocuSeal.
 *
 * The contractor creates the contract and signs first; the customer signs
 * second. Signing status lives at DocuSeal, so whenever someone opens a
 * contract that is still waiting on a signature, the status is fetched again
 * and saved here. (DocuSeal can also push updates by webhook, but it cannot
 * reach a backend running on localhost.)
 *
 * Bad input is an IllegalArgumentException (400). A person who is not one of
 * the two parties gets NotAPartyException (403). DocuSeal problems arrive as
 * IllegalStateException with a message ready to show.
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

    private static final Pattern MONEY = Pattern.compile("\\d{1,8}(\\.\\d{1,2})?");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\n\\r\\t]]");

    private final ContractRepository contractRepository;
    private final UserRepository userRepository;
    private final QuoteRepository quoteRepository;
    private final DocusealClient docuseal;

    public ContractService(ContractRepository contractRepository, UserRepository userRepository,
                           QuoteRepository quoteRepository, DocusealClient docuseal) {
        this.contractRepository = contractRepository;
        this.userRepository = userRepository;
        this.quoteRepository = quoteRepository;
        this.docuseal = docuseal;
    }

    public ContractResponse create(Long contractorId, ContractRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Fill in the contract form first.");
        }
        User contractor = requireUser(contractorId, "contractor",
                "Log in as a contractor to create a contract.");

        String customerUsername = trim(request.getCustomerUsername());
        if (customerUsername == null) {
            throw new IllegalArgumentException("Enter the customer's username.");
        }
        User customer = userRepository.findByUsernameIgnoreCase(customerUsername)
                .filter(user -> "customer".equalsIgnoreCase(user.getRole()))
                .orElseThrow(() -> new IllegalArgumentException("No customer account has the username \""
                        + customerUsername + "\". Check the spelling with the customer."));

        Contract contract = new Contract();
        contract.setContractorId(contractor.getId());
        contract.setCustomerId(customer.getId());
        contract.setQuoteId(checkQuote(request.getQuoteId(), contractor, customer));
        contract.setProjectName(requireText(request.getProjectName(), 100, "Project name"));
        contract.setContractorName(requireText(request.getContractorName(), 100, "Contractor name"));
        contract.setCustomerName(requireText(request.getCustomerName(), 100, "Customer name"));
        contract.setDescription(requireText(request.getDescription(), 2000, "Work description"));
        contract.setCost(requireCost(request.getCost()));

        LocalDate start = requireDate(request.getStartDate(), "start date");
        LocalDate end = requireDate(request.getEndDate(), "completion date");
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("The completion date can't be before the start date.");
        }
        contract.setStartDate(start);
        contract.setEndDate(end);
        contract.setTerms(requireTerms(request.getTerms()));
        contract.setStatus(Contract.AWAITING_CONTRACTOR);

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

        Contract saved = contractRepository.save(contract);
        return toResponse(saved, contractor.getId());
    }

    /**
     * Every contract the person is a party to, newest first. Unfinished ones
     * are checked with DocuSeal; if DocuSeal can't be reached, the last known
     * status is shown instead of failing the whole list.
     */
    public List<ContractResponse> listFor(Long userId) {
        User user = requireUser(userId, null, "Log in to see your contracts.");
        List<Contract> contracts = "contractor".equalsIgnoreCase(user.getRole())
                ? contractRepository.findByContractorIdOrderByIdDesc(user.getId())
                : contractRepository.findByCustomerIdOrderByIdDesc(user.getId());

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

    /** One contract, with its signing status brought up to date. */
    public ContractResponse get(Long contractId, Long userId) {
        Contract contract = requireParty(contractId, userId);
        refresh(contract);
        return toResponse(contract, userId);
    }

    /** The signing link for the person asking, only when it is their turn. */
    public String signingUrl(Long contractId, Long userId) {
        Contract contract = requireParty(contractId, userId);
        refresh(contract);

        if (Contract.SIGNED.equals(contract.getStatus())) {
            throw new IllegalArgumentException("This contract is already signed by both of you.");
        }
        if (Contract.DECLINED.equals(contract.getStatus())) {
            throw new IllegalArgumentException("This contract was declined, so it can't be signed. Create a new one.");
        }
        if (!isTurnOf(contract, userId)) {
            throw new IllegalArgumentException(Contract.AWAITING_CONTRACTOR.equals(contract.getStatus())
                    ? "The contractor signs first. You can sign once they have."
                    : "You have already signed. The customer signs next.");
        }
        return Objects.equals(contract.getContractorId(), userId)
                ? contract.getContractorSigningUrl()
                : contract.getCustomerSigningUrl();
    }

    /** Links to the signed PDF and DocuSeal's audit trail, once both have signed. */
    public SignedFiles signedFiles(Long contractId, Long userId) {
        Contract contract = requireParty(contractId, userId);
        refresh(contract);
        if (!Contract.SIGNED.equals(contract.getStatus())) {
            throw new IllegalArgumentException("The signed copy is ready once both of you have signed.");
        }
        DocusealClient.SubmissionStatus status = docuseal.getSubmission(contract.getDocusealSubmissionId());
        return new SignedFiles(status.documents(), status.auditLogUrl());
    }

    private void refresh(Contract contract) {
        boolean finished = Contract.SIGNED.equals(contract.getStatus()) || Contract.DECLINED.equals(contract.getStatus());
        if (finished || contract.getDocusealSubmissionId() == null) {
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

    private ContractResponse toResponse(Contract contract, Long viewerId) {
        String contractorUsername = userRepository.findById(contract.getContractorId())
                .map(User::getUsername).orElse("Unknown contractor");
        String customerUsername = userRepository.findById(contract.getCustomerId())
                .map(User::getUsername).orElse("Unknown customer");
        return ContractResponse.from(contract, contractorUsername, customerUsername, isTurnOf(contract, viewerId));
    }

    private static boolean isTurnOf(Contract contract, Long userId) {
        return (Contract.AWAITING_CONTRACTOR.equals(contract.getStatus()) && Objects.equals(contract.getContractorId(), userId))
                || (Contract.AWAITING_CUSTOMER.equals(contract.getStatus()) && Objects.equals(contract.getCustomerId(), userId));
    }

    private Contract requireParty(Long contractId, Long userId) {
        if (userId == null) {
            throw new NotAPartyException("Log in to see this contract.");
        }
        Contract contract = contractRepository.findById(contractId)
                .orElseThrow(() -> new NoSuchElementException("That contract no longer exists."));
        if (!Objects.equals(contract.getContractorId(), userId) && !Objects.equals(contract.getCustomerId(), userId)) {
            throw new NotAPartyException("Only the contractor and the customer on this contract can open it.");
        }
        return contract;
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

    /** A quote is optional, but if one is named it must be between these two people. */
    private Long checkQuote(Long quoteId, User contractor, User customer) {
        if (quoteId == null) {
            return null;
        }
        Quote quote = quoteRepository.findById(quoteId)
                .orElseThrow(() -> new IllegalArgumentException("That quote no longer exists. Pick another or leave it blank."));
        if (!Objects.equals(quote.getContractorId(), contractor.getId())
                || !Objects.equals(quote.getCustomerId(), customer.getId())) {
            throw new IllegalArgumentException("That quote is not between you and this customer. Pick another or leave it blank.");
        }
        return quote.getId();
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

    private static BigDecimal requireCost(String value) {
        String text = trim(value);
        if (text == null || !MONEY.matcher(text).matches()) {
            throw new IllegalArgumentException("Enter the total cost in dollars, for example 4500 or 4500.50.");
        }
        BigDecimal cost = new BigDecimal(text);
        if (cost.signum() <= 0) {
            throw new IllegalArgumentException("The total cost must be more than zero.");
        }
        return cost;
    }

    private static LocalDate requireDate(String value, String label) {
        String text = trim(value);
        if (text == null) {
            throw new IllegalArgumentException("Choose the " + label + ".");
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("The " + label + " isn't a real date. Pick it again.");
        }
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
