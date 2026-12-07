package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Rating;
import java.util.List;

/** Shared raw rating totals. Matching retains its own Bayesian scoring and display rounding. */
public record RatingSummary(double sum, int count) {
    public static RatingSummary from(List<Rating> ratings) {
        double sum = 0;
        int count = 0;
        for (Rating rating : ratings) {
            if (rating.getStars() != null) {
                sum += rating.getStars();
                count++;
            }
        }
        return new RatingSummary(sum, count);
    }

    public Double average() {
        return count == 0 ? null : sum / count;
    }
}
