package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Favorite;
import com.homeimprove.backend.model.FavoriteContractor;
import com.homeimprove.backend.model.FavoriteRequest;
import com.homeimprove.backend.model.Rating;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.FavoriteRepository;
import com.homeimprove.backend.repository.RatingRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Saving and listing a customer's favorite contractors.
 *
 * Average rating is worked out the same way MatchingService does it, so a
 * contractor's stars read the same on the search page and the favorites page.
 */
@Service
public class FavoriteService {

    private final FavoriteRepository favoriteRepository;
    private final UserRepository userRepository;
    private final RatingRepository ratingRepository;

    public FavoriteService(FavoriteRepository favoriteRepository,
                           UserRepository userRepository,
                           RatingRepository ratingRepository) {
        this.favoriteRepository = favoriteRepository;
        this.userRepository = userRepository;
        this.ratingRepository = ratingRepository;
    }

    public FavoriteContractor save(FavoriteRequest request) {
        User customer = requireCustomer(request.getCustomerId());
        User contractor = requireContractor(request.getContractorId());

        Favorite existing = favoriteRepository
                .findByCustomerIdAndContractorId(customer.getId(), contractor.getId())
                .orElse(null);
        if (existing != null) {
            return toFavoriteContractor(existing, contractor);
        }

        Favorite favorite = new Favorite();
        favorite.setCustomerId(customer.getId());
        favorite.setContractorId(contractor.getId());
        return toFavoriteContractor(favoriteRepository.save(favorite), contractor);
    }

    public void remove(FavoriteRequest request) {
        if (request.getCustomerId() == null || request.getContractorId() == null) {
            throw new IllegalArgumentException("Both a customer and a contractor are required to remove a saved contractor.");
        }
        favoriteRepository
                .findByCustomerIdAndContractorId(request.getCustomerId(), request.getContractorId())
                .ifPresent(favoriteRepository::delete);
    }

    public List<FavoriteContractor> findForCustomer(Long customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("A customer id is required to list saved contractors.");
        }
        List<FavoriteContractor> saved = new ArrayList<>();
        for (Favorite favorite : favoriteRepository.findByCustomerIdOrderByIdDesc(customerId)) {
            User contractor = userRepository.findById(favorite.getContractorId()).orElse(null);
            if (contractor != null) {
                saved.add(toFavoriteContractor(favorite, contractor));
            }
        }
        return saved;
    }

    private FavoriteContractor toFavoriteContractor(Favorite favorite, User contractor) {
        FavoriteContractor saved = new FavoriteContractor();
        saved.setFavoriteId(favorite.getId());
        saved.setContractorId(contractor.getId());
        saved.setUsername(contractor.getUsername());
        saved.setTrade(contractor.getTrade());
        saved.setServiceArea(contractor.getServiceArea());
        saved.setExperienceYears(contractor.getExperienceYears());
        saved.setAverageRating(averageStars(contractor.getId()));
        return saved;
    }

    private Double averageStars(Long contractorId) {
        List<Rating> ratings = ratingRepository.findByContractorId(contractorId);
        if (ratings.isEmpty()) {
            return null;
        }
        double sum = 0;
        for (Rating rating : ratings) {
            sum += rating.getStars();
        }
        return sum / ratings.size();
    }

    private User requireCustomer(Long customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("Log in as a customer before saving a contractor.");
        }
        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("That customer account no longer exists. Log in again."));
        if (!"customer".equalsIgnoreCase(customer.getRole())) {
            throw new IllegalArgumentException("Only customer accounts can save contractors.");
        }
        return customer;
    }

    private User requireContractor(Long contractorId) {
        if (contractorId == null) {
            throw new IllegalArgumentException("Pick a contractor to save.");
        }
        User contractor = userRepository.findById(contractorId)
                .orElseThrow(() -> new IllegalArgumentException("That contractor is no longer listed."));
        if (!"contractor".equalsIgnoreCase(contractor.getRole())) {
            throw new IllegalArgumentException("That account is not a contractor.");
        }
        return contractor;
    }
}
