package com.homeimprove.backend.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The free rule-based suggestion, materials list and workmanship score. */
class RuleEstimatorTest {

    @Test
    void picksTheTradeAndJobFromTheDescription() {
        var leak = RuleEstimator.suggest("Kitchen sink is leaking under the cabinet");
        assertEquals("Plumbing", leak.trade());
        assertEquals("Leak repair", leak.projectType());
        assertEquals("Tiling/Flooring", RuleEstimator.suggest("Retile the bathroom floor, cracked tiles").trade());
        assertEquals("Electrical", RuleEstimator.suggest("Outlets in the garage stopped working").trade());
        assertEquals("HVAC", RuleEstimator.suggest("Furnace not heating").trade());
        assertEquals("General Carpentry", RuleEstimator.suggest("Rotten deck boards and a loose railing").trade());
        assertNull(RuleEstimator.suggest("Something is wrong").trade());
        assertEquals("Large", RuleEstimator.scope("Remodel the whole basement"));
        assertEquals("Small", RuleEstimator.scope("Small drip"));
        assertEquals("Medium", RuleEstimator.scope("Replace the faucet"));
    }

    @Test
    void materialsComeFromTheMentionedJobsOrTheTradeDefault() {
        var faucet = RuleEstimator.materials("Plumbing", "Replace the bathroom faucet");
        assertEquals("Faucet", faucet.items().get(0).name());
        var none = RuleEstimator.materials("HVAC", "");
        assertEquals("Air filters", none.items().get(0).name());
        var estimate = ProjectSuggestionService.cleaned(faucet, "now");
        assertEquals(80 + 12 + 15 + 6, estimate.lowTotal(), 0.001);
        assertEquals(300 + 30 + 40 + 12, estimate.highTotal(), 0.001);
        assertTrue(RuleEstimator.materials("Roofing", "roof").items().isEmpty());
    }

    @Test
    void workmanshipFromReviewWordsAndPhotos() {
        assertNull(RuleEstimator.workmanship(List.of("On time and friendly"), 0)); // nothing about the work: unrated
        assertEquals(60, RuleEstimator.workmanship(List.of(), 4).score());        // 50 + 4 photos x 2.5
        // 2 quality words (neat, level) + 1 photo: 50 + 16 + 2.5 = 68.5 -> 69
        assertEquals(69, RuleEstimator.workmanship(List.of("Very neat job, shelves are level"), 1).score());
        // "neat" counted once per review even if repeated; one problem word costs 12
        assertEquals(46, RuleEstimator.workmanship(List.of("neat neat", "grout was sloppy"), 0).score());
        assertEquals(0, RuleEstimator.workmanship(List.of("sloppy messy crooked uneven cracked"), 0).score());
        assertEquals(100, RuleEstimator.workmanship(List.of("clean neat tidy careful level straight professional"), 4).score());
    }
}
