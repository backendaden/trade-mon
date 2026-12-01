package com.homeimprove.backend.model;

import java.util.List;
import java.util.Map;

/**
 * One complete run of the matching process: what was asked, what the pipeline
 * did at each step, and the ranked contractors it produced. Sent to the
 * "How this ranking was made" panel and written to the match history file.
 */
public record MatchRun(
        String runId,
        String createdAt,
        String trade,
        String zip,
        String description,
        Integer radiusMiles,
        String sort,
        Map<String, Double> requestedWeights,
        Map<String, Double> appliedWeights,
        Map<String, Integer> importance,
        String startDate,
        int removedUnavailable,
        boolean skillsUsed,
        int candidates,
        int withinRadius,
        int estimatedDistances,
        boolean saved,
        List<String> steps,
        List<MatchResult> results) {

    public MatchRun withSaved(boolean value) {
        return new MatchRun(runId, createdAt, trade, zip, description, radiusMiles, sort, requestedWeights,
                appliedWeights, importance, startDate, removedUnavailable, skillsUsed, candidates, withinRadius, estimatedDistances, value, steps, results);
    }
}
