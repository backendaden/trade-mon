package com.homeimprove.backend.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MatchImportanceTest {

    @Test
    void acceptsSevenRatingsAndOlderSixRatingLinks() {
        assertEquals(100, MatchController.parseImportance("0,0,0,0,0,0,5").workmanship(), 0.001);
        assertEquals(40, MatchController.parseImportance("3,2,2,2,1,2").workmanship(), 0.001);
        assertThrows(IllegalArgumentException.class, () -> MatchController.parseImportance("1,2,3"));
        assertThrows(IllegalArgumentException.class, () -> MatchController.parseImportance("1,2,3,4,5,1,x"));
    }
}
