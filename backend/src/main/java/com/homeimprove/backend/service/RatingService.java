package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Rating;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.RatingRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import java.util.Optional;

/**
 * Saves a customer's rating of a contractor. Ratings feed the matching score,
 * so they are checked before they are kept:
 *
 *   - the rating belongs to the logged-in customer (the id comes from the
 *     session, never from the request body),
 *   - only customers rate, and only contractors are rated,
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
