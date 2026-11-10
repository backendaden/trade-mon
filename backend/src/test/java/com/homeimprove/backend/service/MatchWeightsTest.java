package com.homeimprove.backend.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MatchWeightsTest {

    @Test
    void defaultsAddUpTo100() {
        assertEquals(100, MatchWeights.defaults().total(), 0.001);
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
}
