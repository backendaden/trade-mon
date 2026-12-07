package com.homeimprove.backend.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The scoring rules for one contractor, as small pure functions.
 *
 * Every rule turns a fact about a contractor into a score from 0 to 100.
 * {@link #combine} then multiplies each score by its weight (a percentage)
 * and adds them up, so a contractor's final score is also out of 100 and each
 * criterion's "points" are exactly what it added to that total.
 *
 *   distance     100 at 0 miles, falling in a straight line to 0 at 50 miles
 *   experience   years of experience (capped at 20 years = 70) plus 10 each for a license,
 *                insurance and a business registration, so the profile alone can reach 100
 *   rating       average stars, pulled toward 3.0 until there are several reviews
 *   track record accepted quotes (jobs won) on TRADE-MON, capped at 10 jobs = 100
 *   availability free working days in the two weeks from the customer's start date,
 *                capped at 10 days = 100 (see AvailabilityService)
 *   workmanship  Claude's 0 to 100 review of the contractor's work photos (WorkmanshipService),
 *                or without AI the review-comment rule in RuleEstimator; unrated gets a neutral 50
 *   skills       see SkillMatcher
 */
public final class MatchScorer {

    /** A contractor this far away or farther scores 0 for distance. */
    public static final double SCORING_MILES = 50;
    public static final int EXPERIENCE_CAP_YEARS = 20;
    public static final double YEARS_SHARE = 70;
    public static final double POINTS_PER_CREDENTIAL = 10;
    public static final int TRACK_RECORD_CAP_JOBS = 10;
    public static final int AVAILABILITY_CAP_DAYS = 10;

    /** The rating prior: with no reviews a contractor counts as 3.0 stars, worth 3 reviews of weight. */
    public static final double RATING_PRIOR_STARS = 3.0;
    public static final double RATING_PRIOR_WEIGHT = 3;

    /** Workmanship for a contractor whose photos are not rated (none, or no API key): neither helped nor hurt. */
    public static final double UNRATED_WORKMANSHIP = 50;

    private MatchScorer() {
    }

    /** 100 at the customer's door, 0 at {@link #SCORING_MILES} or more. */
    public static double distanceScore(double miles) {
        if (miles < 0 || Double.isNaN(miles)) {
            return 0;
        }
        return Math.max(0, 100 * (1 - miles / SCORING_MILES));
    }

    /**
     * Used only when a ZIP has no known location: the older estimate based on
     * how close the two ZIP numbers are (100 minus the difference). Not a real distance.
     */
    public static double estimatedDistanceScore(String customerZip, String contractorZip) {
        try {
            int difference = Math.abs(Integer.parseInt(customerZip.trim()) - Integer.parseInt(contractorZip.trim()));
            return Math.max(100 - difference, 0);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Fixed when the account is created: years in the trade plus self-reported credentials. */
    public static double experienceScore(Integer years, int credentials) {
        double fromYears = years == null || years < 0 ? 0
                : Math.min(years, EXPERIENCE_CAP_YEARS) / (double) EXPERIENCE_CAP_YEARS * YEARS_SHARE;
        return fromYears + POINTS_PER_CREDENTIAL * Math.max(0, Math.min(3, credentials));
    }

    /**
     * Average stars, but a single review cannot swing the score: the contractor
     * starts at the prior (3.0 stars, as if they already had 3 reviews) and real
     * reviews move it from there. Five 5-star reviews beat one 5-star review.
     */
    public static double smoothedStars(double starSum, int reviewCount) {
        return (RATING_PRIOR_STARS * RATING_PRIOR_WEIGHT + starSum) / (RATING_PRIOR_WEIGHT + reviewCount);
    }

    public static double ratingScore(double starSum, int reviewCount) {
        return smoothedStars(starSum, reviewCount) / 5.0 * 100;
    }

    public static double trackRecordScore(int acceptedJobs) {
        if (acceptedJobs <= 0) {
            return 0;
        }
        return Math.min(acceptedJobs, TRACK_RECORD_CAP_JOBS) / (double) TRACK_RECORD_CAP_JOBS * 100;
    }

    /** Free working days in the two-week window; 10 or more is full marks. */
    public static double availabilityScore(int freeDays) {
        if (freeDays <= 0) {
            return 0;
        }
        return Math.min(freeDays, AVAILABILITY_CAP_DAYS) / (double) AVAILABILITY_CAP_DAYS * 100;
    }

    public static double workmanshipScore(Integer rated) {
        return rated == null ? UNRATED_WORKMANSHIP : Math.max(0, Math.min(100, rated));
    }

    /**
     * Weighted points for each criterion (score x weight / 100), keyed by
     * criterion name. The weights are scaled to add up to 100 first, so the
     * points add up to the final score.
     */
    public static Map<String, Double> combine(MatchWeights weights, Map<String, Double> criterionScores) {
        MatchWeights w = weights.normalized();
        double[] values = w.toArray();
        Map<String, Double> points = new LinkedHashMap<>();
        for (int i = 0; i < MatchWeights.KEYS.size(); i++) {
            String key = MatchWeights.KEYS.get(i);
            double score = criterionScores.getOrDefault(key, 0.0);
            points.put(key, score * values[i] / 100.0);
        }
        return points;
    }

    public static double sum(Map<String, Double> points) {
        double total = 0;
        for (double value : points.values()) {
            total += value;
        }
        return total;
    }

    public static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
