package com.homeimprove.backend.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@org.junit.jupiter.api.Tag("matching-scoring")
class MatchScorerTest {

    @Test
    void distanceScoreFallsInAStraightLineToZeroAtFiftyMiles() {
        assertEquals(100, MatchScorer.distanceScore(0), 0.001);
        assertEquals(50, MatchScorer.distanceScore(25), 0.001);
        assertEquals(0, MatchScorer.distanceScore(50), 0.001);
        assertEquals(0, MatchScorer.distanceScore(400), 0.001);
        assertEquals(0, MatchScorer.distanceScore(-3), 0.001);
    }

    @Test
    void estimatedDistanceKeepsTheOlderZipNumberRule() {
        assertEquals(100, MatchScorer.estimatedDistanceScore("16001", "16001"), 0.001);
        assertEquals(94, MatchScorer.estimatedDistanceScore("16001", "16007"), 0.001);
        assertEquals(0, MatchScorer.estimatedDistanceScore("16001", "16500"), 0.001);
        assertEquals(0, MatchScorer.estimatedDistanceScore("abc", "16001"), 0.001);
        assertEquals(0, MatchScorer.estimatedDistanceScore(null, "16001"), 0.001);
    }

    @Test
    void experienceIsCappedAtTwentyYears() {
        assertEquals(0, MatchScorer.experienceScore(null, 0), 0.001);
        assertEquals(0, MatchScorer.experienceScore(0, 0), 0.001);
        assertEquals(35, MatchScorer.experienceScore(10, 0), 0.001);
        assertEquals(70, MatchScorer.experienceScore(20, 0), 0.001);
        assertEquals(70, MatchScorer.experienceScore(45, 0), 0.001);
        // Each self-reported credential (license, insurance, registration) adds 10.
        assertEquals(72, MatchScorer.experienceScore(12, 3), 0.001);
        assertEquals(100, MatchScorer.experienceScore(20, 3), 0.001);
        assertEquals(30, MatchScorer.experienceScore(null, 5), 0.001);
    }

    @Test
    void aSingleFiveStarReviewDoesNotBeatManyGoodReviews() {
        double oneReview = MatchScorer.ratingScore(5, 1);
        double manyReviews = MatchScorer.ratingScore(4.8 * 20, 20);
        assertTrue(manyReviews > oneReview, "20 reviews at 4.8 should outrank one 5-star review");
    }

    @Test
    void noReviewsCountsAsThreeStars() {
        assertEquals(60, MatchScorer.ratingScore(0, 0), 0.001);
        assertEquals(3.0, MatchScorer.smoothedStars(0, 0), 0.001);
    }

    @Test
    void trackRecordIsCappedAtTenJobs() {
        assertEquals(0, MatchScorer.trackRecordScore(0), 0.001);
        assertEquals(30, MatchScorer.trackRecordScore(3), 0.001);
        assertEquals(100, MatchScorer.trackRecordScore(25), 0.001);
    }

    @Test
    void pointsAddUpToTheFinalScore() {
        MatchWeights weights = new MatchWeights(30, 20, 20, 20, 10);
        Map<String, Double> scores = Map.of("distance", 80.0, "skills", 70.0, "experience", 50.0,
                "rating", 90.0, "trackRecord", 30.0);

        Map<String, Double> points = MatchScorer.combine(weights, scores);

        assertEquals(24.0, points.get("distance"), 0.001);
        assertEquals(14.0, points.get("skills"), 0.001);
        assertEquals(10.0, points.get("experience"), 0.001);
        assertEquals(18.0, points.get("rating"), 0.001);
        assertEquals(3.0, points.get("trackRecord"), 0.001);
        assertEquals(69.0, MatchScorer.sum(points), 0.001);
    }

    @Test
    void weightsThatDoNotAddUpTo100AreScaledFirst() {
        MatchWeights weights = new MatchWeights(60, 0, 0, 0, 0); // only distance counts
        Map<String, Double> scores = Map.of("distance", 80.0);
        assertEquals(80.0, MatchScorer.sum(MatchScorer.combine(weights, scores)), 0.001);
    }

    @org.junit.jupiter.api.Test
    void unratedWorkmanshipIsNeutralAndRatedIsClamped() {
        assertEquals(50, MatchScorer.workmanshipScore(null), 0.001);
        assertEquals(82, MatchScorer.workmanshipScore(82), 0.001);
        assertEquals(100, MatchScorer.workmanshipScore(130), 0.001);
    }
}
