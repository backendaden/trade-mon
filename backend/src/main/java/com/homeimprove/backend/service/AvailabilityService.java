package com.homeimprove.backend.service;

import com.homeimprove.backend.model.ContractorAvailability;
import com.homeimprove.backend.model.ContractorTimeOff;
import com.homeimprove.backend.repository.ContractorAvailabilityRepository;
import com.homeimprove.backend.repository.ContractorTimeOffRepository;
import com.homeimprove.backend.repository.ScheduledJobRepository;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * How free a contractor is over the two weeks a customer wants to start in.
 *
 * It reads the three things contractors already keep on the Availability and
 * Schedule pages:
 *
 *   - weekly working days (contractor_availability),
 *   - days off and vacations (contractor_time_off),
 *   - jobs already scheduled (scheduled_jobs).
 *
 * A day counts as free when it is a working day, is not a day off and has no
 * scheduled job on it. A contractor who has never filled in their weekly days is
 * treated as working Monday to Friday, and the result says so. When the customer
 * says which weekdays suit them, only days that suit both count.
 *
 * Matching uses this twice: contractors with no free day at all in the window
 * are filtered out before scoring, and the number of free days becomes the
 * availability score (see {@link MatchScorer#availabilityScore}).
 */
@Service
public class AvailabilityService {

    /** How many days from the customer's start date are checked. */
    public static final int WINDOW_DAYS = 14;

    /** What the check found for one contractor. */
    public record Window(LocalDate start, int freeDays, int workingDays, LocalDate nextFreeDate, boolean scheduleSet) {
        public boolean fullyScheduled() {
            return freeDays == 0;
        }
    }

    private static final List<String> DAY_KEYS = List.of("mon", "tue", "wed", "thu", "fri", "sat", "sun");

    private final ContractorAvailabilityRepository weekly;
    private final ContractorTimeOffRepository timeOff;
    private final ScheduledJobRepository jobs;

    public AvailabilityService(ContractorAvailabilityRepository weekly, ContractorTimeOffRepository timeOff,
                               ScheduledJobRepository jobs) {
        this.weekly = weekly;
        this.timeOff = timeOff;
        this.jobs = jobs;
    }

    /** @param customerDays weekdays that suit the customer; null or empty means any day. */
    public Window windowFor(long contractorId, LocalDate start, Set<DayOfWeek> customerDays) {
        List<ContractorAvailability> slots = weekly.findByContractorId(contractorId);
        Set<DayOfWeek> workingDays = new HashSet<>();
        if (slots.isEmpty()) {
            workingDays.addAll(List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY));
        } else {
            for (ContractorAvailability slot : slots) {
                if (slot.isAvailable()) {
                    workingDays.add(DayOfWeek.of(DAY_KEYS.indexOf(slot.dayOfWeek()) + 1));
                }
            }
        }
        if (customerDays != null && !customerDays.isEmpty()) {
            workingDays.retainAll(customerDays);
        }
        Set<LocalDate> daysOff = new HashSet<>();
        for (ContractorTimeOff day : timeOff.findByContractorId(contractorId)) {
            daysOff.add(day.offDate());
        }
        return count(start, workingDays, daysOff, jobs.reservations(contractorId), !slots.isEmpty());
    }

    /** The counting itself, kept free of the database so it can be tested on its own. */
    static Window count(LocalDate start, Set<DayOfWeek> workingDays, Set<LocalDate> daysOff,
                        List<ScheduledJobRepository.Reservation> scheduled, boolean scheduleSet) {
        int free = 0;
        int working = 0;
        LocalDate next = null;
        for (int i = 0; i < WINDOW_DAYS; i++) {
            LocalDate day = start.plusDays(i);
            if (!workingDays.contains(day.getDayOfWeek())) {
                continue;
            }
            working++;
            if (daysOff.contains(day) || isScheduled(day, scheduled)) {
                continue;
            }
            free++;
            if (next == null) {
                next = day;
            }
        }
        return new Window(start, free, working, next, scheduleSet);
    }

    private static boolean isScheduled(LocalDate day, List<ScheduledJobRepository.Reservation> scheduled) {
        for (ScheduledJobRepository.Reservation job : scheduled) {
            if (!day.isBefore(job.scheduledDate()) && !day.isAfter(job.endDate())) {
                return true;
            }
        }
        return false;
    }
}
