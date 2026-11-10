package com.homeimprove.backend.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How much each part of a match counts, as percentages that add up to 100.
 *
 * The five parts are distance, skills, experience, rating and track record.
 * A customer can change them; whatever is sent is checked and then scaled so
 * the total is exactly 100 ({@link #normalized()}). When a search has no
 * project description there is nothing to match skills against, so the skills
 * share is spread over the other four ({@link #withoutSkills()}).
 */
public record MatchWeights(double distance, double skills, double experience, double rating, double trackRecord) {

    public static final List<String> KEYS = List.of("distance", "skills", "experience", "rating", "trackRecord");

    public static MatchWeights defaults() {
        return new MatchWeights(30, 20, 20, 20, 10);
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
            return defaults();
        }
        double scale = 100.0 / total;
        return new MatchWeights(distance * scale, skills * scale, experience * scale,
                rating * scale, trackRecord * scale);
    }

    /** Drops the skills share and rescales the rest, for searches with no description. */
    public MatchWeights withoutSkills() {
        MatchWeights rest = new MatchWeights(distance, 0, experience, rating, trackRecord);
        return rest.total() <= 0 ? new MatchWeights(100, 0, 0, 0, 0) : rest.normalized();
    }

    /** Replaces any weight that was not given (null) with its default. */
    public static MatchWeights fromOptional(Double distance, Double skills, Double experience,
                                            Double rating, Double trackRecord) {
        MatchWeights d = defaults();
        return new MatchWeights(
                distance == null ? d.distance : distance,
                skills == null ? d.skills : skills,
                experience == null ? d.experience : experience,
                rating == null ? d.rating : rating,
                trackRecord == null ? d.trackRecord : trackRecord);
    }

    public double[] toArray() {
        return new double[] {distance, skills, experience, rating, trackRecord};
    }

    public Map<String, Double> asMap() {
        Map<String, Double> map = new LinkedHashMap<>();
        double[] values = toArray();
        for (int i = 0; i < KEYS.size(); i++) {
            map.put(KEYS.get(i), round1(values[i]));
        }
        return map;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
