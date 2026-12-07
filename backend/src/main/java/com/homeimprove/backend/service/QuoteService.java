package com.homeimprove.backend.service;

import com.homeimprove.backend.model.ProjectRequest;
import com.homeimprove.backend.model.Quote;
import com.homeimprove.backend.model.QuoteRequest;
import com.homeimprove.backend.model.QuoteResponse;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.ProjectRequestRepository;
import com.homeimprove.backend.repository.QuoteRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Validates and assembles quotes.
 *
 * Every rule here is enforced server-side: the React form checks the same things
 * first so the user gets a fast answer, but the form is not the gate. Messages
 * are written to be shown to the person who submitted the form.
 */
@Service
@Transactional(readOnly = true)
public class QuoteService {

    private static final int MAX_JOB_TITLE = 100;
    private static final int MAX_DESCRIPTION = 1000;
    private static final BigDecimal MAX_PRICE = new BigDecimal("1000000");
    private static final int MAX_ESTIMATED_DAYS = 365;
    private static final int MAX_HOURS = 2000;

    private static final int MAX_TERMS = 4000;
    private static final int MAX_TERM_LINES = 30;

    private final com.homeimprove.backend.repository.MaterialEstimateRepository materialEstimates;
    private final QuoteRepository quoteRepository;
    private final UserRepository userRepository;
    private final RatingService ratingService;
    private final ProjectRequestRepository projectRequestRepository;
    private final ContractService contractService;

    public QuoteService(QuoteRepository quoteRepository,
                        UserRepository userRepository,
                        RatingService ratingService,
                        ProjectRequestRepository projectRequestRepository,
                        com.homeimprove.backend.repository.MaterialEstimateRepository materialEstimates,
                        ContractService contractService) {
        this.materialEstimates = materialEstimates;
        this.quoteRepository = quoteRepository;
        this.userRepository = userRepository;
        this.ratingService = ratingService;
        this.projectRequestRepository = projectRequestRepository;
        this.contractService = contractService;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuoteResponse submit(QuoteRequest request) {
        User contractor = requireContractor(request.getContractorId());
        User customer;
        ProjectRequest project = null;

        if (request.getProjectRequestId() != null) {
            // Quoting an open project request: the customer comes from the
            // project, not from anything the contractor typed.
            project = lockOpenProject(request.getProjectRequestId());
            customer = userRepository.findById(project.getCustomerId())
                    .orElseThrow(() -> new IllegalArgumentException("The customer who opened that project no longer exists."));

            if (!quoteRepository.findByProjectRequestIdAndContractorId(project.getId(), contractor.getId()).isEmpty()) {
                throw new IllegalArgumentException("You already quoted this project. Edit your existing quote instead.");
            }
        } else {
            customer = requireCustomerByUsername(request.getCustomerUsername());
        }

        Quote quote = new Quote();
        quote.setContractorId(contractor.getId());
        quote.setCustomerId(customer.getId());
        quote.setProjectRequestId(project == null ? null : project.getId());
        applyFields(quote, request);
        quote.setStatus(Quote.SENT);

        return toResponse(quoteRepository.save(quote), contractor, customer);
    }

    /** A contractor editing a quote they already sent, while it is still open. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuoteResponse update(Long quoteId, QuoteRequest request) {
        Quote quote = lockQuote(quoteId);

        User contractor = requireContractor(request.getContractorId());
        if (!quote.getContractorId().equals(contractor.getId())) {
            throw new IllegalArgumentException("You can only edit a quote you sent.");
        }
        if (Quote.ACCEPTED.equals(quote.getStatus())) {
            throw new IllegalArgumentException("That quote was accepted, so it can no longer be changed.");
        }
        if (Quote.DECLINED.equals(quote.getStatus())) {
            throw new IllegalArgumentException("That quote was declined, so it can no longer be changed.");
        }

        applyFields(quote, request);
        return toResponse(quoteRepository.save(quote));
    }

    /**
     * The customer accepts one quote. Everything else on the same project is
     * declined in the same pass, and the project stops taking quotes.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuoteResponse accept(Long quoteId, Long customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("Log in as a customer before accepting a quote.");
        }

        Quote quote = lockQuote(quoteId);

        if (!quote.getCustomerId().equals(customerId)) {
            throw new IllegalArgumentException("You can only accept a quote that was sent to you.");
        }
        if (!Quote.SENT.equals(quote.getStatus())) {
            throw new IllegalArgumentException("Only a sent quote can be accepted. Accepted or declined quotes cannot be accepted again.");
        }

        quote.setStatus(Quote.ACCEPTED);
        quoteRepository.save(quote);

        // Build the signing-ready contract from the quote and its terms. Runs in
        // this transaction, so if DocuSeal rejects it the whole accept rolls back
        // and the customer can try again rather than being left without a contract.
        // Shortcut: this holds the quote/project row locks during the DocuSeal HTTP
        // call; fine at prototype scale, revisit if accepts ever run concurrently.
        contractService.createFromQuote(quote);

        if (quote.getProjectRequestId() != null) {
            for (Quote other : quoteRepository.findByProjectRequestIdOrderByIdDesc(quote.getProjectRequestId())) {
                if (!other.getId().equals(quote.getId()) && Quote.SENT.equals(other.getStatus())) {
                    other.setStatus(Quote.DECLINED);
                    quoteRepository.save(other);
                }
            }
            // This project was locked and checked by lockQuote, in this same transaction.
            ProjectRequest project = projectRequestRepository.findById(quote.getProjectRequestId()).orElseThrow();
            project.setStatus(ProjectRequest.AWARDED);
            projectRequestRepository.save(project);
        }

        return toResponse(quote);
    }

    /** The contractor takes back a quote the customer has not answered yet. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void withdraw(Long quoteId, Long contractorId) {
        if (contractorId == null) {
            throw new IllegalArgumentException("Log in as a contractor to withdraw a quote.");
        }
        Quote quote = lockQuote(quoteId);
        if (!quote.getContractorId().equals(contractorId)) {
            throw new IllegalArgumentException("You can only withdraw a quote you sent.");
        }
        if (!Quote.SENT.equals(quote.getStatus())) {
            throw new IllegalArgumentException("Only a quote that is still waiting for an answer can be withdrawn.");
        }
        quoteRepository.delete(quote);
    }

    /** The customer turns down one quote without accepting another. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuoteResponse decline(Long quoteId, Long customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("Log in as a customer to decline a quote.");
        }
        Quote quote = lockQuote(quoteId);
        if (!quote.getCustomerId().equals(customerId)) {
            throw new IllegalArgumentException("You can only decline a quote that was sent to you.");
        }
        if (!Quote.SENT.equals(quote.getStatus())) {
            throw new IllegalArgumentException("Only a quote that is still waiting for an answer can be declined.");
        }
        quote.setStatus(Quote.DECLINED);
        return toResponse(quoteRepository.save(quote));
    }

    private ProjectRequest lockOpenProject(Long id) {
        ProjectRequest project = projectRequestRepository.findForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("That project request no longer exists."));
        if (!ProjectRequest.OPEN.equals(project.getStatus())
                || quoteRepository.existsByProjectRequestIdAndStatus(id, Quote.ACCEPTED)) {
            throw new IllegalArgumentException("That project has already been awarded, so its quotes cannot be submitted, edited or accepted.");
        }
        return project;
    }

    private Quote lockQuote(Long id) {
        QuoteRepository.Reference reference = quoteRepository.findReference(id)
                .orElseThrow(() -> new IllegalArgumentException("That quote no longer exists."));
        // All project quote writers lock project first, then quote. Direct quotes lock only the quote.
        if (reference.getProjectRequestId() != null) lockOpenProject(reference.getProjectRequestId());
        return quoteRepository.findForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("That quote no longer exists."));
    }

    public List<QuoteResponse> findForCustomer(Long customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("A customer id is required to list quotes.");
        }
        return toResponses(quoteRepository.findByCustomerIdOrderByIdDesc(customerId));
    }

    public List<QuoteResponse> findForContractor(Long contractorId) {
        if (contractorId == null) {
            throw new IllegalArgumentException("A contractor id is required to list quotes.");
        }
        return toResponses(quoteRepository.findByContractorIdOrderByIdDesc(contractorId));
    }

    public List<QuoteResponse> findForProject(Long projectRequestId) {
        if (projectRequestId == null) {
            throw new IllegalArgumentException("A project id is required to list its quotes.");
        }
        return toResponses(quoteRepository.findByProjectRequestIdOrderByIdDesc(projectRequestId));
    }

    public Optional<QuoteResponse> findById(Long id) {
        return quoteRepository.findById(id).map(this::toResponse);
    }

    private List<QuoteResponse> toResponses(List<Quote> quotes) {
        List<QuoteResponse> responses = new ArrayList<>();
        for (Quote quote : quotes) {
            responses.add(toResponse(quote));
        }
        return responses;
    }

    private void applyFields(Quote quote, QuoteRequest request) {
        quote.setJobTitle(requireText(request.getJobTitle(), "job title", MAX_JOB_TITLE));
        quote.setDescription(requireText(request.getDescription(), "description", MAX_DESCRIPTION));
        quote.setPrice(requirePrice(request.getPrice()));
        quote.setEstimatedDays(requireEstimatedDays(request.getEstimatedDays()));
        quote.setHours(optionalHours(request.getHours()));
        quote.setStartDate(requireStartDate(request.getStartDate()));
        quote.setTerms(requireTerms(request.getTerms()));
    }

    /**
     * Contract terms the customer agrees to if they accept. Required, one term
     * per line; blank lines are dropped. Same limits the contract itself uses.
     */
    private String requireTerms(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Enter the contract terms the customer agrees to if they accept this quote.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_TERMS) {
            throw new IllegalArgumentException("Keep the contract terms to " + MAX_TERMS + " characters or fewer.");
        }
        List<String> lines = trimmed.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
        if (lines.size() > MAX_TERM_LINES) {
            throw new IllegalArgumentException("Keep the contract to " + MAX_TERM_LINES + " terms or fewer, one per line.");
        }
        return String.join("\n", lines);
    }

    private QuoteResponse toResponse(Quote quote) {
        User contractor = userRepository.findById(quote.getContractorId()).orElse(null);
        User customer = userRepository.findById(quote.getCustomerId()).orElse(null);
        return toResponse(quote, contractor, customer);
    }

    private QuoteResponse toResponse(Quote quote, User contractor, User customer) {
        QuoteResponse response = new QuoteResponse();
        response.setId(quote.getId());
        response.setContractorId(quote.getContractorId());
        response.setContractorUsername(contractor == null ? "Unknown contractor" : contractor.getUsername());
        response.setContractorTrade(contractor == null ? null : contractor.getTrade());
        response.setContractorRating(ratingService.averageStars(quote.getContractorId()));
        response.setCustomerId(quote.getCustomerId());
        response.setCustomerUsername(customer == null ? "Unknown customer" : customer.getUsername());
        response.setJobTitle(quote.getJobTitle());
        response.setDescription(quote.getDescription());
        response.setPrice(quote.getPrice());
        response.setEstimatedDays(quote.getEstimatedDays());
        response.setHours(quote.getHours());
        response.setStartDate(quote.getStartDate());
        response.setTerms(quote.getTerms());
        response.setStatus(quote.getStatus() == null ? Quote.SENT : quote.getStatus());
        response.setProjectRequestId(quote.getProjectRequestId());
        response.setCreatedAt(quote.getCreatedAt());
        if (quote.getProjectRequestId() != null) {
            materialEstimates.findFirstByProjectRequestIdAndContractorIdOrderByCreatedAtDescIdDesc(
                    quote.getProjectRequestId(), quote.getContractorId()).ifPresent(estimate -> {
                response.setMaterialEstimate(com.homeimprove.backend.model.MaterialEstimateViewResponse.from(estimate));
                // Quote.price already includes labor and materials; estimates are a breakdown only.
            });
        }

        if (quote.getProjectRequestId() != null) {
            projectRequestRepository.findById(quote.getProjectRequestId())
                    .ifPresent(project -> response.setProjectTitle(project.getTrade() + " in " + project.getLocation()));
        }

        return response;
    }

    private User requireContractor(Long contractorId) {
        if (contractorId == null) {
            throw new IllegalArgumentException("Log in as a contractor before sending a quote.");
        }
        User contractor = userRepository.findById(contractorId)
                .orElseThrow(() -> new IllegalArgumentException("That contractor account no longer exists. Log in again."));
        if (!"contractor".equalsIgnoreCase(contractor.getRole())) {
            throw new IllegalArgumentException("Only contractor accounts can send quotes.");
        }
        return contractor;
    }

    private User requireCustomerByUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Enter the username of the customer this quote is for.");
        }
        User customer = userRepository.findByUsername(username.trim())
                .orElseThrow(() -> new IllegalArgumentException(
                        "No customer with that username. Check the spelling, including capital letters."));
        if (!"customer".equalsIgnoreCase(customer.getRole())) {
            throw new IllegalArgumentException("That username belongs to a contractor. Quotes can only be sent to customers.");
        }
        return customer;
    }

    private String requireText(String value, String label, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Enter a " + label + ".");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException("Keep the " + label + " to " + maxLength + " characters or fewer.");
        }
        return trimmed;
    }

    private BigDecimal requirePrice(BigDecimal price) {
        if (price == null) {
            throw new IllegalArgumentException("Enter a price.");
        }
        if (price.signum() <= 0) {
            throw new IllegalArgumentException("Enter a price greater than zero.");
        }
        if (price.compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("Enter a price of $1,000,000 or less.");
        }
        if (price.scale() > 2) {
            throw new IllegalArgumentException("Enter a price with at most two decimal places.");
        }
        return price.setScale(2);
    }

    private Integer requireEstimatedDays(Integer estimatedDays) {
        if (estimatedDays == null) {
            throw new IllegalArgumentException("Enter how many days the job will take.");
        }
        if (estimatedDays < 1) {
            throw new IllegalArgumentException("Enter at least one day.");
        }
        if (estimatedDays > MAX_ESTIMATED_DAYS) {
            throw new IllegalArgumentException("Enter " + MAX_ESTIMATED_DAYS + " days or fewer.");
        }
        return estimatedDays;
    }

    private Integer optionalHours(Integer hours) {
        if (hours == null) return null;
        if (hours < 1) {
            throw new IllegalArgumentException("Enter at least one labour hour, or leave hours blank.");
        }
        if (hours > MAX_HOURS) {
            throw new IllegalArgumentException("Enter " + MAX_HOURS + " labour hours or fewer.");
        }
        return hours;
    }

    private LocalDate requireStartDate(LocalDate startDate) {
        if (startDate == null) {
            throw new IllegalArgumentException("Enter the date you can start.");
        }
        if (startDate.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Enter a start date that is today or later.");
        }
        return startDate;
    }
}
