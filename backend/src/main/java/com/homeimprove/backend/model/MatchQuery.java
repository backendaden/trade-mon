package com.homeimprove.backend.model;

import com.homeimprove.backend.service.MatchWeights;
import com.homeimprove.backend.service.ProjectRequestService;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What a customer asks the matching process for. {@link #validated()} is the
 * single place every input is checked and cleaned, so nothing odd reaches the
 * database or the report files.
 */
public record MatchQuery(String trade, String zip, String description, MatchWeights weights,
                         Integer radiusMiles, String sort, LocalDate startDate, Set<DayOfWeek> customerDays) {

    public static final List<String> SORTS = List.of("score", "distance", "rating", "experience", "availability");
    /** How far ahead a customer may ask a contractor to start. */
    public static final int MAX_DAYS_AHEAD = 365;

    /** Any weekday suits the customer. */
    public MatchQuery(String trade, String zip, String description, MatchWeights weights,
                      Integer radiusMiles, String sort, LocalDate startDate) {
        this(trade, zip, description, weights, radiusMiles, sort, startDate, null);
    }

    /** "mon,wed,sat" to the weekdays that suit the customer; blank means any day. */
    public static Set<DayOfWeek> parseDays(String text) {
        if (text == null || text.isBlank()) return null;
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String part : text.split(",")) {
            int index = DAY_KEYS.indexOf(part.trim().toLowerCase());
            if (index < 0) throw new IllegalArgumentException("Days must be from mon, tue, wed, thu, fri, sat, sun.");
            days.add(DayOfWeek.of(index + 1));
        }
        return days;
    }

    private static final List<String> DAY_KEYS = List.of("mon", "tue", "wed", "thu", "fri", "sat", "sun");

    /** A query with no start date: availability is checked from today. */
    public MatchQuery(String trade, String zip, String description, MatchWeights weights,
                      Integer radiusMiles, String sort) {
        this(trade, zip, description, weights, radiusMiles, sort, null);
    }
    public static final int MAX_DESCRIPTION = 1000;
    public static final int MAX_RADIUS_MILES = 500;
    private static final Pattern ZIP = Pattern.compile("\\d{5}");

    public MatchQuery validated() {
        String cleanTrade = trade == null ? "" : trade.trim();
        if (!ProjectRequestService.TRADES.contains(cleanTrade)) {
            throw new IllegalArgumentException("Choose one of these trades: " + String.join(", ", ProjectRequestService.TRADES) + ".");
        }
        String cleanZip = zip == null ? "" : zip.trim();
        if (!ZIP.matcher(cleanZip).matches()) {
            throw new IllegalArgumentException("Enter a 5-digit ZIP code.");
        }
        String cleanDescription = description == null ? null : description.replaceAll("[\\p{Cntrl}&&[^\\n\\r\\t]]", "").trim();
        if (cleanDescription != null && cleanDescription.length() > MAX_DESCRIPTION) {
            throw new IllegalArgumentException("Keep the project description to " + MAX_DESCRIPTION + " characters or fewer.");
        }
        if (cleanDescription != null && cleanDescription.isEmpty()) {
            cleanDescription = null;
        }
        if (radiusMiles != null && (radiusMiles < 1 || radiusMiles > MAX_RADIUS_MILES)) {
            throw new IllegalArgumentException("The search radius must be from 1 to " + MAX_RADIUS_MILES + " miles.");
        }
        String cleanSort = sort == null || sort.isBlank() ? "score" : sort.trim().toLowerCase();
        if (!SORTS.contains(cleanSort)) {
            throw new IllegalArgumentException("Sort by one of: " + String.join(", ", SORTS) + ".");
        }
        MatchWeights cleanWeights = (weights == null ? MatchWeights.defaults() : weights).validated();
        LocalDate today = LocalDate.now();
        LocalDate cleanStart = startDate == null ? today : startDate;
        if (cleanStart.isBefore(today) || cleanStart.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw new IllegalArgumentException("Choose a start date from today to " + MAX_DAYS_AHEAD + " days ahead.");
        }
        Set<DayOfWeek> cleanDays = customerDays == null || customerDays.isEmpty() ? null : EnumSet.copyOf(customerDays);
        return new MatchQuery(cleanTrade, cleanZip, cleanDescription, cleanWeights, radiusMiles, cleanSort, cleanStart,
                cleanDays);
    }
}
