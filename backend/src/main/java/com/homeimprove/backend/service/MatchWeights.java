package com.homeimprove.backend.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How much each part of a match counts.
 *
 * The seven parts are distance, skills, experience, rating, track record,
 * availability and workmanship. Each one is set on its own, from 0 to 100, and moving one never
 * changes the others: the customer's numbers are kept exactly as they were
 * sent ({@link #asMap()} on the requested weights). Only when the final score
 * is worked out are they turned into shares of 100 ({@link #normalized()}),
 * which is what makes the result a weighted average out of 100.
 *
 * The 1 to 5 importance rating on the Matches page is the same setting in
 * coarser steps: importance n is a weight of n x 20 ({@link #fromImportance}).
 *
 * When a search has no project description there is nothing to match skills
 * against, so the skills share is spread over the other five ({@link #withoutSkills()}).
 */
public record MatchWeights(double distance, double skills, double experience, double rating, double trackRecord,
                           double availability, double workmanship) {

    public static final List<String> KEYS =
            List.of("distance", "skills", "experience", "rating", "trackRecord", "availability", "workmanship");

    /** Weight that one step of the 1 to 5 importance rating is worth. */
    public static final int POINTS_PER_IMPORTANCE = 20;

    /** The six-part form used before workmanship was added: workmanship does not count. */
    public MatchWeights(double distance, double skills, double experience, double rating, double trackRecord,
                        double availability) {
        this(distance, skills, experience, rating, trackRecord, availability, 0);
    }

    /** The five-part form used before availability was added: availability does not count. */
    public MatchWeights(double distance, double skills, double experience, double rating, double trackRecord) {
        this(distance, skills, experience, rating, trackRecord, 0, 0);
    }

    /**
     * Importance 3, 2, 2, 2, 1, 2, 2: distance first, track record least. As
     * shares of the score that is 21.4%, 14.3% each for skills, experience,
     * reviews, availability and workmanship, and 7.1% for track record.
     */
    public static MatchWeights defaults() {
        return new MatchWeights(60, 40, 40, 40, 20, 40, 40);
    }

    /** Six ratings from before workmanship was added: workmanship keeps its default importance. */
    public static MatchWeights fromImportance(int distance, int skills, int experience, int rating,
                                              int trackRecord, int availability) {
        return fromImportance(distance, skills, experience, rating, trackRecord, availability,
                importanceOf(defaults().workmanship));
    }

    /** Builds weights from 0 to 5 importance ratings (0 means "ignore"). */
    public static MatchWeights fromImportance(int distance, int skills, int experience, int rating,
                                              int trackRecord, int availability, int workmanship) {
        int[] levels = {distance, skills, experience, rating, trackRecord, availability, workmanship};
        for (int level : levels) {
            if (level < 0 || level > 5) {
                throw new IllegalArgumentException("Each importance rating must be from 0 to 5.");
            }
        }
        int p = POINTS_PER_IMPORTANCE;
        return new MatchWeights(distance * p, skills * p, experience * p, rating * p, trackRecord * p,
                availability * p, workmanship * p);
    }

    /** The 1 to 5 importance a weight corresponds to (0 when it is switched off). */
    public static int importanceOf(double weight) {
        if (weight <= 0) {
            return 0;
        }
        return (int) Math.max(1, Math.min(5, Math.round(weight / POINTS_PER_IMPORTANCE)));
    }

    /** Rejects negative, missing or absurd values, and a set that adds up to nothing. */
    public MatchWeights validated() {
        for (double value : toArray()) {
            if (Double.isNaN(value) || Double.isInfinite(value) || value < 0 || value > 100) {
                throw new IllegalArgumentException("Each matching weight must be a number from 0 to 100.");
            }
        }
        if (total() <= 0) {
            throw new IllegalArgumentException("At least one matching weight must be above zero.");
        }
        return this;
    }

    public double total() {
        double sum = 0;
        for (double value : toArray()) {
            sum += value;
        }
        return sum;
    }

    /** The same proportions scaled to add up to 100. */
    public MatchWeights normalized() {
        double total = total();
        if (total <= 0) {
            return defaults().normalized();
        }
        double scale = 100.0 / total;
        return new MatchWeights(distance * scale, skills * scale, experience * scale,
                rating * scale, trackRecord * scale, availability * scale, workmanship * scale);
    }

    /** Drops the skills share and rescales the rest, for searches with no description. */
    public MatchWeights withoutSkills() {
        MatchWeights rest = new MatchWeights(distance, 0, experience, rating, trackRecord, availability, workmanship);
        return rest.total() <= 0 ? new MatchWeights(100, 0, 0, 0, 0, 0, 0) : rest.normalized();
    }

    /** Replaces any weight that was not given (null) with its default. */
    public static MatchWeights fromOptional(Double distance, Double skills, Double experience,
                                            Double rating, Double trackRecord, Double availability,
                                            Double workmanship) {
        MatchWeights d = defaults();
        return new MatchWeights(
                distance == null ? d.distance : distance,
                skills == null ? d.skills : skills,
                experience == null ? d.experience : experience,
                rating == null ? d.rating : rating,
                trackRecord == null ? d.trackRecord : trackRecord,
                availability == null ? d.availability : availability,
                workmanship == null ? d.workmanship : workmanship);
    }

    /** Callers that do not know about workmanship get its default weight. */
    public static MatchWeights fromOptional(Double distance, Double skills, Double experience,
                                            Double rating, Double trackRecord, Double availability) {
        return fromOptional(distance, skills, experience, rating, trackRecord, availability, null);
    }

    /** Older callers that do not know about availability get its default weight. */
    public static MatchWeights fromOptional(Double distance, Double skills, Double experience,
                                            Double rating, Double trackRecord) {
        return fromOptional(distance, skills, experience, rating, trackRecord, null, null);
    }

    public double[] toArray() {
        return new double[] {distance, skills, experience, rating, trackRecord, availability, workmanship};
    }

    public Map<String, Double> asMap() {
        Map<String, Double> map = new LinkedHashMap<>();
        double[] values = toArray();
        for (int i = 0; i < KEYS.size(); i++) {
            map.put(KEYS.get(i), round1(values[i]));
        }
        return map;
    }

    /** Each criterion's 0 to 5 importance rating. */
    public Map<String, Integer> importanceMap() {
        Map<String, Integer> map = new LinkedHashMap<>();
        double[] values = toArray();
        for (int i = 0; i < KEYS.size(); i++) {
            map.put(KEYS.get(i), importanceOf(values[i]));
        }
        return map;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
