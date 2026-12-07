package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Rating;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RatingSummaryTest {
    @Test
    void unratedContractorsHaveNoAverageAndMissingStarsDoNotDistortTotals() {
        assertNull(RatingSummary.from(List.of()).average());
        var missing = new Rating();
        var first = new Rating(); first.setStars(3);
        var second = new Rating(); second.setStars(4);
        var summary = RatingSummary.from(List.of(first, missing, second));
        assertEquals(7, summary.sum());
        assertEquals(2, summary.count());
        assertEquals(3.5, summary.average());
    }
}
