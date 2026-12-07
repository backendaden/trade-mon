package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Rating;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.RatingRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Saves a customer's rating of a contractor. Ratings feed the matching score,
 * so they are checked before they are kept:
 *
 *   - the rating belongs to the logged-in customer (the id comes from the
 *     session, never from the request body),
 *   - only customers rate, and only contractors are rated,
 *   - the customer can only rate a contractor who has finished a job for
 *     them: an accepted quote whose latest job status is "completed",
 *   - stars are whole numbers from 1 to 5 and the comment is short plain text,
 *   - one rating per customer per contractor: a new one replaces the old one,
 *     so nobody can pile up five-star ratings.
 */
@Service
public class RatingService {

    public static final int MAX_COMMENT_LENGTH = 1000;

    private final RatingRepository ratings;
    private final UserRepository users;

    public RatingService(RatingRepository ratings, UserRepository users) {
        this.ratings = ratings;
        this.users = users;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Rating submit(Long customerId, Long contractorId, Integer stars, String comment) {
        if (customerId == null) {
            throw new SecurityException("Log in as a customer to leave a rating.");
        }
        Optional<User> customer = users.findById(customerId);
        if (customer.isEmpty() || !"customer".equals(customer.get().getRole())) {
            throw new SecurityException("Only customers can leave a rating.");
        }
        if (contractorId == null) {
            throw new IllegalArgumentException("Choose a contractor to rate.");
        }
        Optional<User> contractor = users.findById(contractorId);
        if (contractor.isEmpty() || !"contractor".equals(contractor.get().getRole())) {
            throw new IllegalArgumentException("That contractor could not be found.");
        }
        if (stars == null || stars < 1 || stars > 5) {
            throw new IllegalArgumentException("Choose a rating from 1 to 5 stars.");
        }

        if (ratings.countCompletedJobs(customerId, contractorId) == 0) {
            throw new IllegalArgumentException(
                    "You can rate a contractor once they have completed a job for you. Their job must be marked completed first.");
        }

        String cleanedComment = cleanComment(comment);
        ratings.lockCustomer(customerId);
        Rating rating = ratings.findFirstByContractorIdAndCustomerIdOrderByIdDesc(contractorId, customerId)
                .orElseGet(Rating::new);
        rating.setContractorId(contractorId);
        rating.setCustomerId(customerId);
        rating.setStars(stars);
        rating.setComment(cleanedComment);
        return ratings.save(rating);
    }

    /**
     * The logged-in customer's finished jobs, each with the rating they gave
     * that contractor (if any). This is the list the Job status page shows
     * under "Rate your finished jobs".
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> rateableJobs(Long customerId) {
        requireCustomer(customerId);
        Map<Long, Rating> mine = new LinkedHashMap<>();
        for (Rating rating : ratings.findByCustomerIdOrderByIdDesc(customerId)) {
            mine.putIfAbsent(rating.getContractorId(), rating);
        }
        List<Map<String, Object>> jobs = new ArrayList<>();
        for (var job : ratings.findCompletedJobs(customerId)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("quoteId", job.getQuoteId());
            row.put("jobTitle", job.getJobTitle());
            row.put("contractorId", job.getContractorId());
            row.put("contractorUsername", job.getContractorUsername());
            row.put("trade", job.getTrade());
            Rating existing = mine.get(job.getContractorId());
            row.put("rating", existing == null ? null : publicView(existing, true));
            jobs.add(row);
        }
        return jobs;
    }

    /** Every review of one contractor, newest first. Who wrote each one is not shown. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> reviewsOf(Long contractorId) {
        if (contractorId == null) {
            throw new IllegalArgumentException("Choose a contractor.");
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (Rating rating : ratings.findByContractorIdOrderByIdDesc(contractorId)) {
            list.add(publicView(rating, false));
        }
        return list;
    }

    /** A customer removes their own rating. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(Long customerId, Long ratingId) {
        requireCustomer(customerId);
        Rating rating = ratings.findById(ratingId)
                .orElseThrow(() -> new IllegalArgumentException("That rating no longer exists."));
        if (!customerId.equals(rating.getCustomerId())) {
            throw new SecurityException("You can only delete a rating you wrote.");
        }
        ratings.delete(rating);
    }

    /**
     * A contractor's average star rating (1 to 5), or null when they have no
     * ratings yet. The one place this average is computed, so it reads the same
     * on the quotes page, the favorites page and anywhere else it is shown.
     */
    @Transactional(readOnly = true)
    public Double averageStars(Long contractorId) {
        double sum = 0;
        int counted = 0;
        for (Rating rating : ratings.findByContractorId(contractorId)) {
            if (rating.getStars() != null) {
                sum += rating.getStars();
                counted++;
            }
        }
        return counted == 0 ? null : sum / counted;
    }

    private void requireCustomer(Long customerId) {
        if (customerId == null) {
            throw new SecurityException("Log in as a customer to manage your ratings.");
        }
        Optional<User> customer = users.findById(customerId);
        if (customer.isEmpty() || !"customer".equals(customer.get().getRole())) {
            throw new SecurityException("Only customers have ratings to manage.");
        }
    }

    private static Map<String, Object> publicView(Rating rating, boolean withContractor) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", rating.getId());
        if (withContractor) {
            view.put("contractorId", rating.getContractorId());
        }
        view.put("stars", rating.getStars());
        view.put("comment", rating.getComment());
        return view;
    }

    /** Trims the comment, removes control characters and checks its length. Blank becomes null. */
    static String cleanComment(String comment) {
        if (comment == null) {
            return null;
        }
        String cleaned = comment.replaceAll("[\\p{Cntrl}&&[^\\n\\r\\t]]", "").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.length() > MAX_COMMENT_LENGTH) {
            throw new IllegalArgumentException("Keep the review to " + MAX_COMMENT_LENGTH + " characters or fewer.");
        }
        return cleaned;
    }
}
