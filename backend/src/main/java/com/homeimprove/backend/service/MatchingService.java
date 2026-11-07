package com.homeimprove.backend.service;

import com.homeimprove.backend.model.MatchResult;
import com.homeimprove.backend.model.Rating;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.RatingRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class MatchingService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private WorkPhotoService workPhotoService;

    /** How many work photos a match card shows. */
    private static final int PHOTOS_PER_MATCH = 3;

    /** The free search: no description to read, so skills do not change the order. */
    public List<MatchResult> findMatches(String trade, String customerZip) {
        return findMatches(trade, customerZip, null);
    }

    /**
     * Matching for a saved project. When the description has words a skill can
     * match, skill fit becomes a fourth part of the score; otherwise the
     * original three-part formula is used unchanged.
     */
    public List<MatchResult> findMatches(String trade, String customerZip, String projectText) {
        List<User> contractors = userRepository.findByRoleAndTrade("contractor", trade);
        boolean useSkills = SkillMatcher.hasMatchableWords(projectText);

        List<MatchResult> results = contractors.stream()
            .map(contractor -> buildMatchResult(contractor, customerZip, useSkills ? projectText : null))
            .sorted(Comparator.comparing(MatchResult::getMatchScore).reversed())
            .collect(Collectors.toList());

        return results;
    }

    private MatchResult buildMatchResult(User contractor, String customerZip, String projectText) {
        double distanceScore = calculateDistanceScore(customerZip, contractor.getServiceArea());
        double experienceScore = calculateExperienceScore(contractor.getExperienceYears());
        double averageRating = calculateAverageRating(contractor.getId());
        double ratingScore = (averageRating / 5.0) * 100;

        List<String> skills = SkillMatcher.splitSkills(contractor.getSkills());
        double finalScore;
        List<String> matchedSkills = List.of();
        if (projectText == null) {
            finalScore = (distanceScore * 0.40) + (experienceScore * 0.35) + (ratingScore * 0.25);
        } else {
            SkillMatcher.Fit fit = SkillMatcher.fit(projectText, skills, contractor.getBio());
            matchedSkills = fit.matchedSkills();
            finalScore = (fit.score() * 0.30) + (distanceScore * 0.30)
                    + (experienceScore * 0.20) + (ratingScore * 0.20);
        }

        MatchResult result = new MatchResult();
        result.setContractorId(contractor.getId());
        result.setUsername(contractor.getUsername());
        result.setTrade(contractor.getTrade());
        result.setServiceArea(contractor.getServiceArea());
        result.setExperienceYears(contractor.getExperienceYears());
        result.setAverageRating(averageRating);
        result.setMatchScore(Math.round(finalScore * 10.0) / 10.0);

        // Credentials are shown to customers but do not change the score: they are unverified claims.
        result.setLicenseProvided(contractor.getLicenseNumber() != null);
        result.setInsuranceProvided(contractor.getInsuranceCompany() != null && contractor.getInsurancePolicy() != null);
        result.setRegistrationProvided(contractor.getBusinessRegistration() != null);
        List<Long> photoIds = workPhotoService.idsFor(contractor.getId());
        result.setWorkPhotoIds(photoIds.subList(0, Math.min(PHOTOS_PER_MATCH, photoIds.size())));
        result.setSkills(skills);
        result.setMatchedSkills(matchedSkills);

        return result;
    }

    private double calculateDistanceScore(String customerZip, String contractorZip) {
        try {
            int custZip = Integer.parseInt(customerZip.trim());
            int contZip = Integer.parseInt(contractorZip.trim());
            int diff = Math.abs(custZip - contZip);
            double score = 100 - diff;
            return Math.max(score, 0);
        } catch (Exception e) {
            return 0;
        }
    }

    private double calculateExperienceScore(Integer years) {
        if (years == null) return 0;
        double capped = Math.min(years, 20);
        return (capped / 20.0) * 100;
    }

    private double calculateAverageRating(Long contractorId) {
        List<Rating> ratings = ratingRepository.findByContractorId(contractorId);
        if (ratings.isEmpty()) return 2.5; // neutral default if no ratings yet

        double sum = 0;
        for (Rating r : ratings) {
            sum += r.getStars();
        }
        return sum / ratings.size();
    }
}
