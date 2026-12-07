package com.homeimprove.backend.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@org.junit.jupiter.api.Tag("matching-scoring")
class MatchWeightsTest {

    @Test
    void defaultsScaleTo100AndSitOnTheImportanceSteps() {
        assertEquals(100, MatchWeights.defaults().normalized().total(), 0.001);
        assertEquals(java.util.List.of(3, 2, 2, 2, 1, 2, 2), java.util.List.copyOf(MatchWeights.defaults().importanceMap().values()));
        assertEquals(60 * 100.0 / 280, MatchWeights.defaults().normalized().distance(), 0.001);
        assertEquals(40 * 100.0 / 280, MatchWeights.defaults().normalized().workmanship(), 0.001);
    }

    @Test
    void normalizedScalesToExactly100KeepingProportions() {
        MatchWeights weights = new MatchWeights(2, 1, 1, 1, 0).normalized();
        assertEquals(100, weights.total(), 0.001);
        assertEquals(40, weights.distance(), 0.001);
        assertEquals(20, weights.skills(), 0.001);
    }

    @Test
    void withoutSkillsSpreadsTheSkillsShareOverTheRest() {
        MatchWeights weights = new MatchWeights(30, 20, 20, 20, 10).withoutSkills();
        assertEquals(0, weights.skills(), 0.001);
        assertEquals(100, weights.total(), 0.001);
        assertEquals(37.5, weights.distance(), 0.001);
    }

    @Test
    void withoutSkillsStillWorksWhenSkillsWasTheOnlyWeight() {
        MatchWeights weights = new MatchWeights(0, 100, 0, 0, 0).withoutSkills();
        assertEquals(100, weights.distance(), 0.001);
    }

    @Test
    void missingWeightsFallBackToTheDefaults() {
        MatchWeights weights = MatchWeights.fromOptional(50.0, null, null, null, null);
        assertEquals(50, weights.distance(), 0.001);
        assertEquals(MatchWeights.defaults().skills(), weights.skills(), 0.001);
    }

    @Test
    void badWeightsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MatchWeights(-1, 20, 20, 20, 10).validated());
        assertThrows(IllegalArgumentException.class, () -> new MatchWeights(101, 0, 0, 0, 0).validated());
        assertThrows(IllegalArgumentException.class, () -> new MatchWeights(0, 0, 0, 0, 0).validated());
        assertThrows(IllegalArgumentException.class, () -> new MatchWeights(Double.NaN, 1, 1, 1, 1).validated());
    }

    @Test
    void importanceRatingsBecomeWeightsOfTwentyPerStep() {
        MatchWeights weights = MatchWeights.fromImportance(5, 0, 3, 4, 1, 2);
        assertEquals(100, weights.distance(), 0.001);
        assertEquals(0, weights.skills(), 0.001);
        assertEquals(60, weights.experience(), 0.001);
        assertEquals(40, weights.availability(), 0.001);
        // Six ratings come from before workmanship: it keeps its default importance of 2.
        assertEquals(java.util.List.of(5, 0, 3, 4, 1, 2, 2), java.util.List.copyOf(weights.importanceMap().values()));
        assertEquals(100, MatchWeights.fromImportance(0, 0, 0, 0, 0, 0, 5).workmanship(), 0.001);
        assertThrows(IllegalArgumentException.class, () -> MatchWeights.fromImportance(6, 1, 1, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> MatchWeights.fromImportance(1, 1, 1, 1, 1, 1, 6));
    }

    @Test
    void settingOneWeightLeavesTheOthersExactlyAsTheyWere() {
        MatchWeights before = new MatchWeights(30, 20, 15, 15, 10, 10);
        MatchWeights after = new MatchWeights(100, 20, 15, 15, 10, 10);
        assertEquals(before.skills(), after.skills(), 0.001);
        assertEquals(before.asMap().get("availability"), after.asMap().get("availability"));
    }
}
