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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.regex.Pattern;

@Service
public class ContractService {

    public static class NotAPartyException extends RuntimeException {
        public NotAPartyException(String message) {
            super(message);
        }
    }

    private static final Pattern MONEY = Pattern.compile("\\d{1,8}(\\.\\d{1,2})?");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\n\\r\\t]]");

    private final ContractRepository contractRepository;
    private final UserRepository userRepository;
    private final QuoteRepository quoteRepository;

    public ContractService(ContractRepository contractRepository, UserRepository userRepository,
                           QuoteRepository quoteRepository) {
        this.contractRepository = contractRepository;
        this.userRepository = userRepository;
        this.quoteRepository = quoteRepository;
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

        Contract saved = contractRepository.save(contract);
        return toResponse(saved, contractor.getId());
    }

    public List<ContractResponse> listFor(Long userId) {
        User user = requireUser(userId, null, "Log in to see your contracts.");
        List<Contract> contracts = "contractor".equalsIgnoreCase(user.getRole())
                ? contractRepository.findByContractorIdOrderByIdDesc(user.getId())
                : contractRepository.findByCustomerIdOrderByIdDesc(user.getId());

        return contracts.stream().map(contract -> toResponse(contract, user.getId())).toList();
    }

    public ContractResponse get(Long contractId, Long userId) {
        Contract contract = contractRepository.findById(contractId)
                .orElseThrow(() -> new NoSuchElementException("That contract no longer exists."));
        checkParty(contract, userId);
        return toResponse(contract, userId);
    }

    @Transactional
    public ContractResponse sign(Long contractId, Long userId, String fullName, boolean agreed) {
        Contract contract = requireTurn(contractId, userId);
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
            contract.setStatus(Contract.AWAITING_CUSTOMER);
        } else {
            contract.setCustomerSignature(signature);
            contract.setCustomerSignedAt(Instant.now());
            contract.setStatus(Contract.SIGNED);
        }
        return toResponse(contractRepository.save(contract), userId);
    }

    @Transactional
    public ContractResponse decline(Long contractId, Long userId) {
        Contract contract = requireTurn(contractId, userId);
        contract.setStatus(Contract.DECLINED);
        return toResponse(contractRepository.save(contract), userId);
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

    private static boolean isTurnOf(Contract contract, Long userId) {
        return (Contract.AWAITING_CONTRACTOR.equals(contract.getStatus()) && Objects.equals(contract.getContractorId(), userId))
                || (Contract.AWAITING_CUSTOMER.equals(contract.getStatus()) && Objects.equals(contract.getCustomerId(), userId));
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
