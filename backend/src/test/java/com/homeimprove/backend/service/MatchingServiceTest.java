package com.homeimprove.backend.service;

import com.homeimprove.backend.model.MatchQuery;
import com.homeimprove.backend.model.MatchResult;
import com.homeimprove.backend.model.MatchRun;
import com.homeimprove.backend.model.Quote;
import com.homeimprove.backend.model.Rating;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.QuoteRepository;
import com.homeimprove.backend.repository.RatingRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@org.junit.jupiter.api.Tag("trade-availability-filtering")
@org.junit.jupiter.api.Tag("matching-scoring")
class MatchingServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final RatingRepository ratings = mock(RatingRepository.class);
    private final QuoteRepository quotes = mock(QuoteRepository.class);
    private final WorkPhotoService photos = mock(WorkPhotoService.class);
    private final AvailabilityService availability = mock(AvailabilityService.class);
    private final MatchingService service = new MatchingService();

    private static User contractor(long id, String name, String zip, int years, String skills) {
        User user = new User();
        user.setId(id);
        user.setUsername(name);
        user.setRole("contractor");
        user.setTrade("Plumbing");
        user.setServiceArea(zip);
        user.setExperienceYears(years);
        user.setSkills(skills);
        return user;
    }

    private static List<Rating> stars(int... values) {
        List<Rating> list = new ArrayList<>();
        for (int value : values) {
            Rating rating = new Rating();
            rating.setStars(value);
            list.add(rating);
        }
        return list;
    }

    @BeforeEach
    void wire() {
        ReflectionTestUtils.setField(service, "userRepository", users);
        ReflectionTestUtils.setField(service, "ratingRepository", ratings);
        ReflectionTestUtils.setField(service, "quoteRepository", quotes);
        ReflectionTestUtils.setField(service, "workPhotoService", photos);
        ReflectionTestUtils.setField(service, "availabilityService", availability);
        // Everyone has the same free time unless a test says otherwise.
        when(availability.windowFor(anyLong(), any(), any())).thenAnswer(call ->
                new AvailabilityService.Window(call.getArgument(1), 10, 10, call.getArgument(1), true));
        ReflectionTestUtils.setField(service, "zipLocator", ZipLocator.fromText("""
                16001,40.8607,-79.9000
                16057,41.0640,-80.0500
                16066,40.6850,-80.1070
                10001,40.7506,-73.9972
                """));
        when(photos.idsFor(anyLong())).thenReturn(List.of());
        when(ratings.findByContractorId(anyLong())).thenReturn(List.of());
        when(quotes.findByContractorIdOrderByIdDesc(anyLong())).thenReturn(List.of());
    }

    private MatchQuery query(String description, Integer radius, String sort) {
        return new MatchQuery("Plumbing", "16001", description, MatchWeights.defaults(), radius, sort);
    }

    @Test
    void closerContractorRanksFirstWhenEverythingElseIsEqual() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(
                contractor(1, "far_pipes", "16066", 10, null),
                contractor(2, "near_pipes", "16001", 10, null)));

        MatchRun run = service.run(query(null, null, "score"));

        assertEquals("near_pipes", run.results().get(0).getUsername());
        assertEquals(1, run.results().get(0).getRank());
        assertEquals(0.0, run.results().get(0).getDistanceMiles(), 0.01);
        assertFalse(run.skillsUsed());
        assertEquals(0.0, run.appliedWeights().get("skills"), 0.001);
    }

    @Test
    void contributionsAddUpToTheScore() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(contractor(1, "a", "16057", 12, "Leak repair")));
        when(ratings.findByContractorId(1L)).thenReturn(stars(5, 4, 5));

        MatchResult result = service.run(query("There is a leak under the sink", null, "score")).results().get(0);

        double sum = result.getScoreContributions().values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(result.getMatchScore(), sum, 0.3); // each part is rounded to one decimal
        assertEquals(List.of("Leak repair"), result.getMatchedSkills());
        assertEquals(3, result.getReviewCount());
    }

    @Test
    void theRadiusRemovesFarContractorsAndTheStepsSayHowMany() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(
                contractor(1, "near", "16001", 5, null),
                contractor(2, "far", "10001", 5, null)));

        MatchRun run = service.run(query(null, 25, "score"));

        assertEquals(1, run.results().size());
        assertEquals(2, run.candidates());
        assertEquals(1, run.withinRadius());
        assertTrue(run.steps().stream().anyMatch(step -> step.startsWith("Removed 1 contractor")));
    }

    @Test
    void aZipWithNoKnownLocationIsEstimatedNotDropped() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(contractor(1, "mystery", "16999", 5, null)));

        MatchResult result = service.run(query(null, 25, "score")).results().get(0);

        assertTrue(result.isDistanceEstimated());
        assertNull(result.getDistanceMiles());
    }

    @Test
    void noReviewsMeansNoAverageButTheRatingScoreIsNeutral() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(contractor(1, "new", "16001", 5, null)));

        MatchResult result = service.run(query(null, null, "score")).results().get(0);

        assertNull(result.getAverageRating());
        assertEquals(60.0, result.getCriterionScores().get("rating"), 0.001);
    }

    @Test
    void acceptedQuotesBuildTheTrackRecord() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(contractor(1, "busy", "16001", 5, null)));
        Quote accepted = new Quote();
        accepted.setStatus(Quote.ACCEPTED);
        Quote sent = new Quote();
        sent.setStatus(Quote.SENT);
        when(quotes.findByContractorIdOrderByIdDesc(1L)).thenReturn(List.of(accepted, accepted, sent));

        MatchResult result = service.run(query(null, null, "score")).results().get(0);

        assertEquals(2, result.getAcceptedJobs());
        assertEquals(20.0, result.getCriterionScores().get("trackRecord"), 0.001);
    }

    @Test
    void sortingByDistanceOverridesTheScoreOrder() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(
                contractor(1, "veteran_far", "16066", 20, null),
                contractor(2, "rookie_near", "16001", 0, null)));
        when(ratings.findByContractorId(1L)).thenReturn(stars(5, 5, 5, 5, 5));

        MatchRun byScore = service.run(query(null, null, "score"));
        MatchRun byDistance = service.run(query(null, null, "distance"));

        assertEquals("rookie_near", byDistance.results().get(0).getUsername());
        assertEquals("veteran_far", byScore.results().get(0).getUsername());
    }

    @Test
    void tiesAreBrokenTheSameWayEveryTime() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(
                contractor(1, "zed", "16001", 5, null),
                contractor(2, "amy", "16001", 5, null)));

        for (int i = 0; i < 3; i++) {
            assertEquals("amy", service.run(query(null, null, "score")).results().get(0).getUsername());
        }
    }

    @Test
    void theExplanationNamesTheRankTheScoreAndTheFacts() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(contractor(1, "dave", "16057", 12, null)));
        when(ratings.findByContractorId(1L)).thenReturn(stars(5, 4));

        String text = service.run(query(null, null, "score")).results().get(0).getExplanation();

        assertTrue(text.startsWith("Ranked #1 with "), text);
        assertTrue(text.contains("12 years of experience"), text);
        assertTrue(text.contains("4.5 stars from 2 reviews"), text);
    }

    @Test
    void badInputIsRejectedBeforeAnyLookup() {
        assertThrows(IllegalArgumentException.class, () -> service.run(new MatchQuery("Astrology", "16001", null, MatchWeights.defaults(), null, "score")));
        assertThrows(IllegalArgumentException.class, () -> service.run(new MatchQuery("Plumbing", "1600", null, MatchWeights.defaults(), null, "score")));
        assertThrows(IllegalArgumentException.class, () -> service.run(new MatchQuery("Plumbing", "16001", null, MatchWeights.defaults(), 0, "score")));
        assertThrows(IllegalArgumentException.class, () -> service.run(new MatchQuery("Plumbing", "16001", null, MatchWeights.defaults(), null, "random")));
        assertThrows(IllegalArgumentException.class, () -> service.run(new MatchQuery("Plumbing", "16001", "x".repeat(1001), MatchWeights.defaults(), null, "score")));
        assertThrows(IllegalArgumentException.class, () -> service.run(new MatchQuery("Plumbing", "16001", null, new MatchWeights(0, 0, 0, 0, 0), null, "score")));
    }

    @Test
    void theOlderTwoArgumentSearchStillWorks() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(contractor(1, "a", "16001", 5, null)));
        assertEquals(1, service.findMatches("Plumbing", "16001").size());
    }

    @Test
    void aFullyScheduledContractorIsFilteredOutBeforeScoring() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(
                contractor(1, "free_pipes", "16001", 5, null),
                contractor(2, "scheduled_pipes", "16001", 20, null)));
        when(availability.windowFor(org.mockito.ArgumentMatchers.eq(2L), any(), any())).thenAnswer(call ->
                new AvailabilityService.Window(call.getArgument(1), 0, 10, null, true));

        MatchRun run = service.run(query(null, null, "score"));

        assertEquals(1, run.results().size());
        assertEquals("free_pipes", run.results().get(0).getUsername());
        assertEquals(1, run.removedUnavailable());
        assertTrue(run.steps().stream().anyMatch(step -> step.contains("removed 1 contractor with no free day")));
    }

    @Test
    void moreFreeDaysScoresHigherOnAvailabilityAndCanSortSoonestFirst() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(
                contractor(1, "busy", "16001", 10, null),
                contractor(2, "open", "16001", 10, null)));
        java.time.LocalDate today = java.time.LocalDate.now();
        when(availability.windowFor(org.mockito.ArgumentMatchers.eq(1L), any(), any())).thenReturn(
                new AvailabilityService.Window(today, 2, 10, today.plusDays(9), true));
        when(availability.windowFor(org.mockito.ArgumentMatchers.eq(2L), any(), any())).thenReturn(
                new AvailabilityService.Window(today, 10, 10, today, true));

        MatchRun byScore = service.run(query(null, null, "score"));
        assertEquals("open", byScore.results().get(0).getUsername());
        assertEquals(100.0, byScore.results().get(0).getCriterionScores().get("availability"), 0.01);
        assertEquals(20.0, byScore.results().get(1).getCriterionScores().get("availability"), 0.01);

        MatchRun soonest = service.run(query(null, null, "availability"));
        assertEquals("open", soonest.results().get(0).getUsername());
        assertEquals(today.toString(), soonest.results().get(0).getNextAvailableDate());
    }

    @Test
    void theCustomersOwnWeightsAreReportedUnchanged() {
        when(users.findByRoleAndTrade("contractor", "Plumbing")).thenReturn(List.of(contractor(1, "a", "16001", 5, null)));
        MatchWeights mine = new MatchWeights(100, 40, 60, 80, 20, 100);

        MatchRun run = service.run(new MatchQuery("Plumbing", "16001", "leak", mine, null, "score"));

        // Raising one weight never lowers the others the customer set.
        assertEquals(100.0, run.requestedWeights().get("distance"), 0.001);
        assertEquals(60.0, run.requestedWeights().get("experience"), 0.001);
        assertEquals(5, run.importance().get("availability"));
        assertEquals(1, run.importance().get("trackRecord"));
    }

    @Test
    void aStartDateInThePastIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.run(new MatchQuery("Plumbing", "16001", null,
                MatchWeights.defaults(), null, "score", java.time.LocalDate.now().minusDays(1))));
    }
}
