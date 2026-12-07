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
 *   4. drops contractors with no free working day in the two weeks from the
 *      customer's start date (AvailabilityService),
 *   5. scores each contractor on distance, skills, experience, rating, track
 *      record and availability (MatchScorer, SkillMatcher),
 *   6. weights the scores (MatchWeights) and adds them up,
 *   7. ranks the contractors and writes a plain-English reason for each rank.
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

    @Autowired
    private AvailabilityService availabilityService;

    /** How many work photos a match card shows. */
    private static final int PHOTOS_PER_MATCH = 3;

    private static final Map<String, String> LABELS = Map.of(
            "distance", "distance", "skills", "skills", "experience", "experience",
            "rating", "reviews", "trackRecord", "track record", "availability", "availability",
            "workmanship", "workmanship");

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
        int removedUnavailable = 0;
        int assumedHours = 0;

        for (User contractor : contractors) {
            Optional<Double> miles = zipLocator.milesBetween(query.zip(), contractor.getServiceArea());
            if (query.radiusMiles() != null && miles.isPresent() && miles.get() > query.radiusMiles()) {
                removedByRadius++;
                continue;
            }
            AvailabilityService.Window window = availabilityService.windowFor(contractor.getId(), query.startDate(),
                    query.customerDays());
            if (window.fullyScheduled()) {
                removedUnavailable++;
                continue;
            }
            if (!window.scheduleSet()) {
                assumedHours++;
            }
            if (miles.isPresent()) {
                measured++;
            } else {
                estimated++;
            }
            scored.add(buildMatchResult(contractor, query, miles, window, applied, useSkills));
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
        steps.add("Checked availability for the " + AvailabilityService.WINDOW_DAYS + " days from " + query.startDate()
                + (query.customerDays() == null ? "" : " on your days (" + describeDays(query.customerDays()) + ")")
                + " (working days, days off and scheduled jobs): removed " + removedUnavailable + " contractor"
                + (removedUnavailable == 1 ? "" : "s") + " with no free day"
                + (assumedHours > 0 ? "; " + assumedHours + " had not set weekly hours, so Monday to Friday was assumed." : "."));
        steps.add(useSkills
                ? "Compared the project description with each contractor's skills and bio."
                : "No project description to read, so the skills share was spread over the other criteria.");
        steps.add("Your importance ratings (1 to 5): " + describeImportance(query.weights()) + ".");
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
                query.weights().asMap(), applied.asMap(), query.weights().importanceMap(),
                query.startDate().toString(), removedUnavailable, useSkills,
                contractors.size(), contractors.size() - removedByRadius, estimated,
                false, steps, scored);
    }

    private MatchResult buildMatchResult(User contractor, MatchQuery query, Optional<Double> miles,
                                         AvailabilityService.Window window, MatchWeights applied, boolean useSkills) {
        List<Rating> reviews = ratingRepository.findByContractorId(contractor.getId());
        RatingSummary ratings = RatingSummary.from(reviews);
        List<Long> photoIds = workPhotoService.idsFor(contractor.getId());
        // The AI score when one exists, otherwise the free rule-based one (RuleEstimator).
        Integer workmanship = contractor.getWorkmanshipScore();
        String workmanshipNotes = contractor.getWorkmanshipNotes();
        if (workmanship == null) {
            RuleEstimator.Workmanship rule = RuleEstimator.workmanship(reviews.stream()
                    .map(Rating::getComment).filter(c -> c != null).toList(), photoIds.size());
            if (rule != null) {
                workmanship = rule.score();
                workmanshipNotes = rule.notes();
            }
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
        boolean license = contractor.getLicenseNumber() != null;
        boolean insurance = contractor.getInsuranceCompany() != null && contractor.getInsurancePolicy() != null;
        boolean registration = contractor.getBusinessRegistration() != null;
        int credentials = (license ? 1 : 0) + (insurance ? 1 : 0) + (registration ? 1 : 0);
        scores.put("experience", MatchScorer.round1(MatchScorer.experienceScore(contractor.getExperienceYears(), credentials)));
        scores.put("rating", MatchScorer.round1(MatchScorer.ratingScore(ratings.sum(), ratings.count())));
        scores.put("trackRecord", MatchScorer.round1(MatchScorer.trackRecordScore(acceptedJobs)));
        scores.put("availability", MatchScorer.round1(MatchScorer.availabilityScore(window.freeDays())));
        scores.put("workmanship", MatchScorer.round1(MatchScorer.workmanshipScore(workmanship)));

        Map<String, Double> points = MatchScorer.combine(applied, scores);
        Map<String, Double> roundedPoints = new LinkedHashMap<>();
        points.forEach((key, value) -> roundedPoints.put(key, MatchScorer.round1(value)));

        MatchResult result = new MatchResult();
        result.setContractorId(contractor.getId());
        result.setUsername(contractor.getUsername());
        result.setTrade(contractor.getTrade());
        result.setServiceArea(contractor.getServiceArea());
        result.setExperienceYears(contractor.getExperienceYears());
        result.setAverageRating(ratings.average() == null ? null : MatchScorer.round1(ratings.average()));
        result.setReviewCount(ratings.count());
        result.setAcceptedJobs(acceptedJobs);
        result.setDistanceMiles(miles.map(MatchScorer::round1).orElse(null));
        result.setDistanceEstimated(miles.isEmpty());
        result.setCriterionScores(scores);
        result.setScoreContributions(roundedPoints);
        result.setMatchScore(MatchScorer.round1(MatchScorer.sum(points)));
        result.setFreeDays(window.freeDays());
        result.setNextAvailableDate(window.nextFreeDate() == null ? null : window.nextFreeDate().toString());
        result.setAvailabilitySet(window.scheduleSet());
        result.setWorkmanshipScore(workmanship);
        result.setWorkmanshipNotes(workmanshipNotes);

        // Credentials are self-reported and unverified; they add to the experience score and are labelled so.
        result.setLicenseProvided(license);
        result.setInsuranceProvided(insurance);
        result.setRegistrationProvided(registration);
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
            case "availability" -> Comparator
                    .comparing((MatchResult r) -> r.getNextAvailableDate() == null ? "9999-12-31" : r.getNextAvailableDate())
                    .thenComparing(Comparator.comparing((MatchResult r) -> r.getFreeDays() == null ? 0 : r.getFreeDays()).reversed())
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
        if (r.getFreeDays() != null) {
            facts.add(r.getFreeDays() + " free day" + (r.getFreeDays() == 1 ? "" : "s") + " in the next two weeks"
                    + (r.getNextAvailableDate() == null ? "" : ", first on " + r.getNextAvailableDate())
                    + (r.isAvailabilitySet() ? "" : " (weekly hours not set)"));
        }
        facts.add(r.getWorkmanshipScore() == null ? "workmanship not rated yet"
                : "workmanship " + r.getWorkmanshipScore() + "/100");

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
            Double value = r.getCriterionScores().get(key);
            if (value == null) {
                continue;
            }
            double score = value;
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

    private static String describeDays(java.util.Set<java.time.DayOfWeek> days) {
        return days.stream().map(d -> d.getDisplayName(java.time.format.TextStyle.SHORT, Locale.US))
                .collect(java.util.stream.Collectors.joining(", "));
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

    private static String describeImportance(MatchWeights weights) {
        Map<String, Integer> map = weights.importanceMap();
        List<String> parts = new ArrayList<>();
        for (String key : MatchWeights.KEYS) {
            parts.add(LABELS.get(key) + " " + (map.get(key) == 0 ? "off" : map.get(key)));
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
            case "availability" -> "soonest available first";
            default -> "overall match score";
        };
    }
}
