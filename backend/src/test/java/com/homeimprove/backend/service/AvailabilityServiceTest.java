package com.homeimprove.backend.service;

import com.homeimprove.backend.repository.ScheduledJobRepository;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@org.junit.jupiter.api.Tag("trade-availability-filtering")
class AvailabilityServiceTest {

    private static final Set<DayOfWeek> WEEKDAYS = Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
    /** A Monday, so the two-week window holds exactly ten weekdays. */
    private static final LocalDate MONDAY = LocalDate.of(2027, 1, 4);

    private static ScheduledJobRepository.Reservation job(LocalDate from, LocalDate to) {
        return new ScheduledJobRepository.Reservation(1, "Job", from, to, LocalTime.of(8, 0), LocalTime.of(16, 0));
    }

    @Test
    void anEmptyWeekdayScheduleHasTenFreeDays() {
        var window = AvailabilityService.count(MONDAY, WEEKDAYS, Set.of(), List.of(), true);
        assertEquals(10, window.freeDays());
        assertEquals(10, window.workingDays());
        assertEquals(MONDAY, window.nextFreeDate());
    }

    @Test
    void daysOffAndScheduledJobsAreNotFree() {
        var window = AvailabilityService.count(MONDAY, WEEKDAYS, Set.of(MONDAY),
                List.of(job(MONDAY.plusDays(1), MONDAY.plusDays(3))), true);
        assertEquals(6, window.freeDays());
        assertEquals(MONDAY.plusDays(4), window.nextFreeDate());
    }

    @Test
    void aContractorFullyScheduledIsFullyScheduled() {
        var window = AvailabilityService.count(MONDAY, WEEKDAYS, Set.of(),
                List.of(job(MONDAY.minusDays(2), MONDAY.plusDays(20))), true);
        assertTrue(window.fullyScheduled());
        assertNull(window.nextFreeDate());
    }

    @Test
    void onlyTheWorkingDaysTheyChoseCount() {
        var window = AvailabilityService.count(MONDAY, Set.of(DayOfWeek.SATURDAY), Set.of(), List.of(), true);
        assertEquals(2, window.freeDays());
        assertEquals(MONDAY.plusDays(5), window.nextFreeDate());
    }

    @Test
    void scoreIsFullAtTenFreeDays() {
        assertEquals(100, MatchScorer.availabilityScore(12), 0.001);
        assertEquals(50, MatchScorer.availabilityScore(5), 0.001);
        assertEquals(0, MatchScorer.availabilityScore(0), 0.001);
    }

    @Test
    void onlyDaysThatSuitTheCustomerCount() {
        var service = new AvailabilityService(
                org.mockito.Mockito.mock(com.homeimprove.backend.repository.ContractorAvailabilityRepository.class),
                org.mockito.Mockito.mock(com.homeimprove.backend.repository.ContractorTimeOffRepository.class),
                org.mockito.Mockito.mock(ScheduledJobRepository.class));
        // No weekly hours set, so Monday to Friday is assumed: 10 free days in two weeks.
        assertEquals(10, service.windowFor(1, MONDAY, null).freeDays());
        assertEquals(2, service.windowFor(1, MONDAY, Set.of(DayOfWeek.MONDAY)).freeDays());
        var weekendOnly = service.windowFor(1, MONDAY, Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        assertTrue(weekendOnly.fullyScheduled());
    }
}
