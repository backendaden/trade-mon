package com.homeimprove.backend.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZipLocatorTest {

    private final ZipLocator locator = ZipLocator.fromText("""
            # comment line
            10001,40.7506,-73.9972
            90001,33.9731,-118.2479
            bad row
            12345,notanumber,5
            """);

    @Test
    void readsRowsAndSkipsCommentsAndBadRows() {
        assertEquals(2, locator.knownZipCount());
        assertTrue(locator.find("10001").isPresent());
        assertTrue(locator.find("12345").isEmpty());
        assertTrue(locator.find(null).isEmpty());
    }

    @Test
    void newYorkToLosAngelesIsAboutTwentyEightHundredMiles() {
        double miles = locator.milesBetween("10001", "90001").orElseThrow();
        assertEquals(2450, miles, 60); // great-circle distance
    }

    @Test
    void aZipIsZeroMilesFromItself() {
        assertEquals(0, locator.milesBetween(" 10001 ", "10001").orElseThrow(), 0.001);
    }

    @Test
    void anUnknownZipHasNoDistance() {
        assertTrue(locator.milesBetween("10001", "99999").isEmpty());
    }

    @Test
    void theBundledFileLoadsAndMeasuresTheDemoArea() {
        ZipLocator bundled = new ZipLocator();
        assertTrue(bundled.knownZipCount() >= 10);
        double miles = bundled.milesBetween("16001", "16057").orElseThrow();
        assertTrue(miles > 10 && miles < 30, "Butler to Slippery Rock should be a short drive, was " + miles);
    }
}
