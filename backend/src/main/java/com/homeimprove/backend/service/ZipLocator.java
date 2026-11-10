package com.homeimprove.backend.service;

import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Turns ZIP codes into places on the map, and two places into miles.
 *
 * The coordinates are read from src/main/resources/zip-centroids.csv when the
 * server starts (a file operation) and kept in a HashMap, so each lookup is a
 * single map read. The distance between two ZIP codes is the great-circle
 * (haversine) distance between their centres.
 *
 * A ZIP that is not in the file has no known location. Callers get an empty
 * Optional and fall back to the older "closeness of the ZIP numbers" estimate,
 * and the match result says its distance was estimated.
 */
@Component
public class ZipLocator {

    private static final double EARTH_RADIUS_MILES = 3958.8;

    /** A point on the earth in degrees. */
    public record Point(double latitude, double longitude) {
    }

    private final Map<String, Point> centroids;

    /** Used by Spring: loads the bundled file. */
    public ZipLocator() {
        this.centroids = loadFromClasspath("/zip-centroids.csv");
    }

    /** Used by tests: loads rows from any reader. */
    public ZipLocator(Reader reader) {
        this.centroids = parse(reader);
    }

    public static ZipLocator fromText(String csv) {
        return new ZipLocator(new StringReader(csv));
    }

    public int knownZipCount() {
        return centroids.size();
    }

    public Optional<Point> find(String zip) {
        if (zip == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(centroids.get(zip.trim()));
    }

    /** Miles between two ZIP codes, or empty when either one is not in the file. */
    public Optional<Double> milesBetween(String zipA, String zipB) {
        Optional<Point> a = find(zipA);
        Optional<Point> b = find(zipB);
        if (a.isEmpty() || b.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(haversineMiles(a.get(), b.get()));
    }

    /** Great-circle distance in miles between two points. */
    public static double haversineMiles(Point a, Point b) {
        double lat1 = Math.toRadians(a.latitude());
        double lat2 = Math.toRadians(b.latitude());
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b.longitude() - a.longitude());
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_MILES * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    private static Map<String, Point> loadFromClasspath(String resource) {
        try (InputStream in = ZipLocator.class.getResourceAsStream(resource)) {
            if (in == null) {
                // No file: every lookup is empty and matching uses its fallback. Not fatal.
                return new HashMap<>();
            }
            return parse(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + resource, e);
        }
    }

    private static Map<String, Point> parse(Reader reader) {
        Map<String, Point> map = new HashMap<>();
        try (BufferedReader lines = new BufferedReader(reader)) {
            String line;
            while ((line = lines.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split(",");
                if (parts.length != 3 || !parts[0].trim().matches("\\d{5}")) {
                    continue; // skip a malformed row instead of failing the whole file
                }
                try {
                    map.put(parts[0].trim(), new Point(Double.parseDouble(parts[1].trim()),
                            Double.parseDouble(parts[2].trim())));
                } catch (NumberFormatException ignored) {
                    // bad coordinates: skip the row
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the ZIP file", e);
        }
        return map;
    }
}
