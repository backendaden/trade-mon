package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Quote;
import com.homeimprove.backend.model.QuoteRequest;
import com.homeimprove.backend.model.QuoteResponse;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.QuoteRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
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
public class QuoteService {

    private static final int MAX_JOB_TITLE = 100;
    private static final int MAX_DESCRIPTION = 1000;
    private static final BigDecimal MAX_PRICE = new BigDecimal("1000000");
    private static final int MAX_ESTIMATED_DAYS = 365;

    private final QuoteRepository quoteRepository;
    private final UserRepository userRepository;

    public QuoteService(QuoteRepository quoteRepository, UserRepository userRepository) {
        this.quoteRepository = quoteRepository;
        this.userRepository = userRepository;
    }

    public QuoteResponse submit(QuoteRequest request) {
        User contractor = requireContractor(request.getContractorId());
        User customer = requireCustomerByUsername(request.getCustomerUsername());

        String jobTitle = requireText(request.getJobTitle(), "job title", MAX_JOB_TITLE);
        String description = requireText(request.getDescription(), "description", MAX_DESCRIPTION);
        BigDecimal price = requirePrice(request.getPrice());
        Integer estimatedDays = requireEstimatedDays(request.getEstimatedDays());

        Quote quote = new Quote();
        quote.setContractorId(contractor.getId());
        quote.setCustomerId(customer.getId());
        quote.setJobTitle(jobTitle);
        quote.setDescription(description);
        quote.setPrice(price);
        quote.setEstimatedDays(estimatedDays);

        return toResponse(quoteRepository.save(quote), contractor, customer);
    }

    public List<QuoteResponse> findForCustomer(Long customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("A customer id is required to list quotes.");
        }
        List<QuoteResponse> responses = new ArrayList<>();
        for (Quote quote : quoteRepository.findByCustomerIdOrderByIdDesc(customerId)) {
            responses.add(toResponse(quote));
        }
        return responses;
    }

    public List<QuoteResponse> findForContractor(Long contractorId) {
        if (contractorId == null) {
            throw new IllegalArgumentException("A contractor id is required to list quotes.");
        }
        List<QuoteResponse> responses = new ArrayList<>();
        for (Quote quote : quoteRepository.findByContractorIdOrderByIdDesc(contractorId)) {
            responses.add(toResponse(quote));
        }
        return responses;
    }

    public Optional<QuoteResponse> findById(Long id) {
        return quoteRepository.findById(id).map(this::toResponse);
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
        response.setCustomerId(quote.getCustomerId());
        response.setCustomerUsername(customer == null ? "Unknown customer" : customer.getUsername());
        response.setJobTitle(quote.getJobTitle());
        response.setDescription(quote.getDescription());
        response.setPrice(quote.getPrice());
        response.setEstimatedDays(quote.getEstimatedDays());
        response.setCreatedAt(quote.getCreatedAt());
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
}
