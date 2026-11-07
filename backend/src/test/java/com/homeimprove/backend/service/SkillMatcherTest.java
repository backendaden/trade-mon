package com.homeimprove.backend.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillMatcherTest {

    @Test
    void roofingSkillMatchesARoofDescription() {
        SkillMatcher.Fit fit = SkillMatcher.fit(
                "Shingles are missing and the roof leaks over the kitchen.",
                List.of("Roofing", "Decks"), null);

        assertEquals(List.of("Roofing"), fit.matchedSkills());
        assertEquals(70, fit.score());
    }

    @Test
    void multiWordSkillNeedsEveryWord() {
        List<String> skills = List.of("Water heaters");

        assertEquals(List.of("Water heaters"),
                SkillMatcher.fit("Our water heater stopped heating", skills, null).matchedSkills());
        assertTrue(SkillMatcher.fit("Water stain on the ceiling", skills, null).matchedSkills().isEmpty());
    }

    @Test
    void moreMatchedSkillsAndBioWordsScoreHigher() {
        String project = "Leaking roof and the gutters are falling off";

        double one = SkillMatcher.fit(project, List.of("Roofing"), null).score();
        double two = SkillMatcher.fit(project, List.of("Roofing", "Gutters"), null).score();
        double withBio = SkillMatcher.fit(project, List.of("Roofing", "Gutters"),
                "I fix leaks and replace gutters on older homes.").score();

        assertTrue(two > one);
        assertTrue(withBio > two);
        assertTrue(withBio <= 100);
    }

    @Test
    void commonWordsNeverCountAsAMatch() {
        SkillMatcher.Fit fit = SkillMatcher.fit("I need some work done on my house", List.of("Home repair"),
                "Years of experience with home repair work.");

        assertEquals(0, fit.score());
        assertFalse(SkillMatcher.hasMatchableWords("I need some work done on my house"));
    }

    @Test
    void cleanSkillsTrimsAndDropsDuplicates() {
        assertEquals(List.of("Roofing", "Gutters"),
                SkillMatcher.cleanSkills(List.of(" Roofing ", "roofing", "", "Gutters")));
    }

    @Test
    void cleanSkillsRejectsCommasAndLongLists() {
        assertThrows(IllegalArgumentException.class, () -> SkillMatcher.cleanSkills(List.of("Roofing, siding")));
        assertThrows(IllegalArgumentException.class, () -> SkillMatcher.cleanSkills(
                List.of("a1", "a2", "a3", "a4", "a5", "a6", "a7", "a8", "a9", "a10", "a11")));
    }

    @Test
    void storedSkillsRoundTrip() {
        List<String> skills = List.of("Roofing", "Deck repair");
        assertEquals(skills, SkillMatcher.splitSkills(SkillMatcher.joinSkills(skills)));
    }
}
