package com.homeimprove.backend.service;

import com.homeimprove.backend.model.MatchQuery;
import com.homeimprove.backend.model.MatchResult;
import com.homeimprove.backend.model.MatchRun;
import com.homeimprove.backend.model.Quote;
import com.homeimprove.backend.model.Rating;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.QuoteRepository;
import com.homeimprove.backend.repository.RatingRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The matching process. For one customer request it
 *
 *   1. finds every contractor in the trade,
 *   2. measures the distance from the customer's ZIP to each (ZipLocator),
 *   3. drops contractors outside the search radius, if the customer set one,
 *   4. scores each contractor on distance, skills, experience, rating and
 *      track record (MatchScorer, SkillMatcher),
 *   5. weights the scores (MatchWeights) and adds them up,
 *   6. ranks the contractors and writes a plain-English reason for each rank.
 *
 * Every step is written into the returned MatchRun so the customer, and the
 * history report, can see how the ranking came about.
 */
@Service
public class MatchingService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private QuoteRepository quoteRepository;

    @Autowired
    private WorkPhotoService workPhotoService;

    @Autowired
    private ZipLocator zipLocator;

    /** How many work photos a match card shows. */
    private static final int PHOTOS_PER_MATCH = 3;

    private static final Map<String, String> LABELS = Map.of(
            "distance", "distance", "skills", "skills", "experience", "experience",
            "rating", "reviews", "trackRecord", "track record");

    /** The free search: no description to read, so skills do not change the order. */
    public List<MatchResult> findMatches(String trade, String customerZip) {
        return findMatches(trade, customerZip, null);
    }

    /** Matching for a saved project: its description is used for skill matching. */
    public List<MatchResult> findMatches(String trade, String customerZip, String projectText) {
        MatchQuery query = new MatchQuery(trade, customerZip, projectText, MatchWeights.defaults(), null, "score");
        return run(query).results();
    }

    public MatchRun run(MatchQuery rawQuery) {
        MatchQuery query = rawQuery.validated();
        List<String> steps = new ArrayList<>();

        List<User> contractors = userRepository.findByRoleAndTrade("contractor", query.trade());
        steps.add("Found " + contractors.size() + " " + query.trade() + " contractor"
                + (contractors.size() == 1 ? "" : "s") + " on TRADE-MON.");

        boolean useSkills = SkillMatcher.hasMatchableWords(query.description());
        MatchWeights applied = useSkills ? query.weights().normalized() : query.weights().withoutSkills();

        List<MatchResult> scored = new ArrayList<>();
        int measured = 0;
        int estimated = 0;
        int removedByRadius = 0;

        for (User contractor : contractors) {
            Optional<Double> miles = zipLocator.milesBetween(query.zip(), contractor.getServiceArea());
            if (query.radiusMiles() != null && miles.isPresent() && miles.get() > query.radiusMiles()) {
                removedByRadius++;
                continue;
            }
            if (miles.isPresent()) {
                measured++;
            } else {
                estimated++;
            }
            scored.add(buildMatchResult(contractor, query, miles, applied, useSkills));
        }

        steps.add("Measured the distance from ZIP " + query.zip() + " to " + measured + " contractor"
                + (measured == 1 ? "" : "s") + (estimated > 0
                ? "; " + estimated + " had a ZIP with no known location, so their distance was estimated from the ZIP numbers."
                : "."));
        if (query.radiusMiles() != null) {
            steps.add("Removed " + removedByRadius + " contractor" + (removedByRadius == 1 ? "" : "s")
                    + " more than " + query.radiusMiles() + " miles away.");
        } else {
            steps.add("No search radius set, so no one was removed for distance.");
        }
        steps.add(useSkills
                ? "Compared the project description with each contractor's skills and bio."
                : "No project description to read, so the skills share was spread over the other criteria.");
        steps.add("Scored each contractor and applied the weights: " + describeWeights(applied) + ".");

        scored.sort(comparatorFor(query.sort()));
        for (int i = 0; i < scored.size(); i++) {
            MatchResult result = scored.get(i);
            result.setRank(i + 1);
            result.setExplanation(explain(result, applied, useSkills));
        }
        steps.add("Ranked " + scored.size() + " contractor" + (scored.size() == 1 ? "" : "s")
                + " by " + sortDescription(query.sort()) + ".");

        return new MatchRun(
                UUID.randomUUID().toString().substring(0, 8),
                Instant.now().toString(),
                query.trade(), query.zip(), query.description(), query.radiusMiles(), query.sort(),
                query.weights().normalized().asMap(), applied.asMap(), useSkills,
                contractors.size(), contractors.size() - removedByRadius, estimated,
                false, steps, scored);
    }

    private MatchResult buildMatchResult(User contractor, MatchQuery query, Optional<Double> miles,
                                         MatchWeights applied, boolean useSkills) {
        List<Rating> ratings = ratingRepository.findByContractorId(contractor.getId());
        double starSum = 0;
        for (Rating rating : ratings) {
            starSum += rating.getStars();
        }
        int acceptedJobs = (int) quoteRepository.findByContractorIdOrderByIdDesc(contractor.getId()).stream()
                .filter(quote -> Quote.ACCEPTED.equals(quote.getStatus()))
                .count();

        List<String> skills = SkillMatcher.splitSkills(contractor.getSkills());
        SkillMatcher.Fit fit = useSkills
                ? SkillMatcher.fit(query.description(), skills, contractor.getBio())
                : new SkillMatcher.Fit(0, List.of());

        Map<String, Double> scores = new LinkedHashMap<>();
        scores.put("distance", MatchScorer.round1(miles.isPresent()
                ? MatchScorer.distanceScore(miles.get())
                : MatchScorer.estimatedDistanceScore(query.zip(), contractor.getServiceArea())));
        scores.put("skills", MatchScorer.round1(fit.score()));
        scores.put("experience", MatchScorer.round1(MatchScorer.experienceScore(contractor.getExperienceYears())));
        scores.put("rating", MatchScorer.round1(MatchScorer.ratingScore(starSum, ratings.size())));
        scores.put("trackRecord", MatchScorer.round1(MatchScorer.trackRecordScore(acceptedJobs)));

        Map<String, Double> points = MatchScorer.combine(applied, scores);
        Map<String, Double> roundedPoints = new LinkedHashMap<>();
        points.forEach((key, value) -> roundedPoints.put(key, MatchScorer.round1(value)));

        MatchResult result = new MatchResult();
        result.setContractorId(contractor.getId());
        result.setUsername(contractor.getUsername());
        result.setTrade(contractor.getTrade());
        result.setServiceArea(contractor.getServiceArea());
        result.setExperienceYears(contractor.getExperienceYears());
        result.setAverageRating(ratings.isEmpty() ? null : MatchScorer.round1(starSum / ratings.size()));
        result.setReviewCount(ratings.size());
        result.setAcceptedJobs(acceptedJobs);
        result.setDistanceMiles(miles.map(MatchScorer::round1).orElse(null));
        result.setDistanceEstimated(miles.isEmpty());
        result.setCriterionScores(scores);
        result.setScoreContributions(roundedPoints);
        result.setMatchScore(MatchScorer.round1(MatchScorer.sum(points)));

        // Credentials are shown to customers but do not change the score: they are unverified claims.
        result.setLicenseProvided(contractor.getLicenseNumber() != null);
        result.setInsuranceProvided(contractor.getInsuranceCompany() != null && contractor.getInsurancePolicy() != null);
        result.setRegistrationProvided(contractor.getBusinessRegistration() != null);
        List<Long> photoIds = workPhotoService.idsFor(contractor.getId());
        result.setWorkPhotoIds(photoIds.subList(0, Math.min(PHOTOS_PER_MATCH, photoIds.size())));
        result.setSkills(skills);
        result.setMatchedSkills(fit.matchedSkills());
        return result;
    }

    /** Best score first; ties go to the better rating, then more experience, then name, so the order never flickers. */
    static Comparator<MatchResult> comparatorFor(String sort) {
        Comparator<MatchResult> byScore = Comparator.comparing(MatchResult::getMatchScore).reversed();
        Comparator<MatchResult> tieBreak = byScore
                .thenComparing(Comparator.comparing((MatchResult r) -> r.getCriterionScores().get("rating")).reversed())
                .thenComparing(Comparator.comparing((MatchResult r) -> r.getExperienceYears() == null ? 0 : r.getExperienceYears()).reversed())
                .thenComparing(r -> r.getUsername() == null ? "" : r.getUsername().toLowerCase(Locale.ROOT));
        return switch (sort) {
            case "distance" -> Comparator
                    .comparing((MatchResult r) -> r.getDistanceMiles() == null ? Double.MAX_VALUE : r.getDistanceMiles())
                    .thenComparing(tieBreak);
            case "rating" -> Comparator
                    .comparing((MatchResult r) -> r.getCriterionScores().get("rating")).reversed()
                    .thenComparing(tieBreak);
            case "experience" -> Comparator
                    .comparing((MatchResult r) -> r.getExperienceYears() == null ? 0 : r.getExperienceYears()).reversed()
                    .thenComparing(tieBreak);
            default -> tieBreak;
        };
    }

    /** One sentence on why a contractor ranked where they did. */
    static String explain(MatchResult r, MatchWeights applied, boolean useSkills) {
        List<String> facts = new ArrayList<>();
        if (r.getDistanceMiles() != null) {
            facts.add(String.format(Locale.US, "%.1f miles away", r.getDistanceMiles()));
        }
        if (useSkills && !r.getMatchedSkills().isEmpty()) {
            facts.add("matches " + String.join(", ", r.getMatchedSkills()));
        }
        if (r.getExperienceYears() != null) {
            facts.add(r.getExperienceYears() + " years of experience");
        }
        facts.add(r.getReviewCount() == 0 ? "no reviews yet"
                : String.format(Locale.US, "%.1f stars from %d review%s", r.getAverageRating(), r.getReviewCount(),
                r.getReviewCount() == 1 ? "" : "s"));
        if (r.getAcceptedJobs() > 0) {
            facts.add(r.getAcceptedJobs() + " accepted job" + (r.getAcceptedJobs() == 1 ? "" : "s"));
        }

        String strongest = null;
        String weakest = null;
        double high = -1;
        double low = 101;
        double[] weights = applied.toArray();
        for (int i = 0; i < MatchWeights.KEYS.size(); i++) {
            if (weights[i] <= 0) {
                continue; // a criterion that does not count cannot be a strength or a weakness
            }
            String key = MatchWeights.KEYS.get(i);
            double score = r.getCriterionScores().get(key);
            if (score > high) {
                high = score;
                strongest = key;
            }
            if (score < low) {
                low = score;
                weakest = key;
            }
        }

        StringBuilder text = new StringBuilder(String.format(Locale.US, "Ranked #%d with %.1f out of 100: ",
                r.getRank(), r.getMatchScore()));
        text.append(String.join("; ", facts)).append('.');
        if (strongest != null && weakest != null && !strongest.equals(weakest)) {
            text.append(" Strongest on ").append(LABELS.get(strongest))
                    .append(", weakest on ").append(LABELS.get(weakest)).append('.');
        }
        return text.toString();
    }

    private static String describeWeights(MatchWeights weights) {
        Map<String, Double> map = weights.asMap();
        List<String> parts = new ArrayList<>();
        for (String key : MatchWeights.KEYS) {
            if (map.get(key) > 0) {
                parts.add(LABELS.get(key) + " " + trim(map.get(key)) + "%");
            }
        }
        return String.join(", ", parts);
    }

    private static String trim(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static String sortDescription(String sort) {
        return switch (sort) {
            case "distance" -> "closest first";
            case "rating" -> "highest rated first";
            case "experience" -> "most experienced first";
            default -> "overall match score";
        };
    }
}
