package com.homeimprove.backend.service;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Scheduling accepted jobs onto a contractor's calendar.
 *
 * Before a job is saved it is checked against the contractor's weekly working
 * hours, days off and their other scheduled jobs, all under the contractor lock so two
 * scheduled jobs cannot slip in at once. A version number catches edits made in another
 * browser session, and completed jobs cannot be moved.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class ScheduledJobService {
    private static final List<String> DAYS = List.of("mon", "tue", "wed", "thu", "fri", "sat", "sun");
    private final UserRepository users;
    private final ScheduledJobRepository jobs;
    private final ContractorAvailabilityRepository availability;
    private final ContractorTimeOffRepository timeOff;
    public ScheduledJobService(UserRepository users, ScheduledJobRepository jobs,
            ContractorAvailabilityRepository availability, ContractorTimeOffRepository timeOff) {
        this.users = users; this.jobs = jobs; this.availability = availability; this.timeOff = timeOff;
    }
    private User requireUser(Long id) {
        if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in to see your jobs.");
        var user = users.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in again to see your jobs."));
        if (!List.of("customer", "contractor").contains(user.getRole()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account cannot access schedules.");
        return user;
    }
    @Transactional(readOnly = true)
    public List<ScheduledJob> list(Long id) {
        var user = requireUser(id);
        return jobs.list(user.getId(), "contractor".equals(user.getRole()));
    }
    public ScheduledJob save(Long id, long quote, ScheduleJobRequest r) {
        if (!"contractor".equals(requireUser(id).getRole()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only contractors can schedule jobs.");
        validate(r);
        jobs.lockContractor(id);
        if (!jobs.lockAcceptedQuote(id, quote)) throw new ResponseStatusException(HttpStatus.NOT_FOUND,
            "That accepted job is not available to your account.");
        var old = jobs.find(quote).orElseThrow();
        // Idempotent retry after a lost response; no duplicate row or history entry.
        if (old.version() > 0 && Objects.equals(old.scheduledDate(), r.scheduledDate())
                && Objects.equals(old.startTime(), r.startTime()) && Objects.equals(old.endTime(), r.endTime())
                && old.durationDays() == r.durationDays()) return old;
        if (old.version() != r.version()) throw conflict("This schedule changed in another session. Reload jobs before rescheduling.");
        if ("completed".equals(old.status())) throw conflict("Completed jobs cannot be rescheduled.");
        if (r.scheduledDate().isBefore(LocalDate.now()))
            throw new IllegalArgumentException("The start date cannot be in the past.");
        LocalDate end = r.scheduledDate().plusDays(r.durationDays() - 1);
        var slots = availability.findByContractorId(id);
        var off = timeOff.findByContractorId(id).stream().map(ContractorTimeOff::offDate).toList();
        for (int i = 0; i < r.durationDays(); i++) {
            LocalDate date = r.scheduledDate().plusDays(i);
            if (off.contains(date)) throw conflict(date + " is saved as a day off or vacation.");
            String key = DAYS.get(date.getDayOfWeek().getValue() - 1);
            var slot = slots.stream().filter(s -> s.dayOfWeek().equals(key)).findFirst().orElse(null);
            if (slot == null || !slot.isAvailable())
                throw conflict("No working availability is saved for " + date + " (" + key + "). Set availability first.");
            if (r.startTime().isBefore(slot.startTime()) || r.endTime().isAfter(slot.endTime()))
                throw conflict(date + " is outside your working hours (" + slot.startTime() + "–" + slot.endTime() + ").");
        }
        jobs.conflict(id, quote, r.scheduledDate(), end, r.startTime(), r.endTime()).ifPresent(title -> {
            throw conflict("The requested dates and daily times overlap with \"" + title + "\". Choose another time.");
        });
        jobs.save(quote, id, old.customerId(), r);
        jobs.history(quote, old.status(), (old.version() == 0 ? "Scheduled" : "Rescheduled") + " for "
            + r.scheduledDate() + " through " + end + ", daily " + r.startTime() + "–" + r.endTime());
        return jobs.find(quote).orElseThrow();
    }
    public ScheduledJob cancelScheduledJob(Long id, long quote, Long version) {
        if (!"contractor".equals(requireUser(id).getRole()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only contractors can cancel scheduled jobs.");
        if (version == null || version < 1) throw new IllegalArgumentException("Load the current scheduled job before canceling.");
        jobs.lockContractor(id);
        if (!jobs.lockAcceptedQuote(id, quote)) throw new ResponseStatusException(HttpStatus.NOT_FOUND,
            "That accepted job is not available to your account.");
        var old = jobs.find(quote).orElseThrow();
        if (old.version() != version) throw conflict("This schedule changed. Reload jobs before canceling.");
        if ("completed".equals(old.status())) throw conflict("Completed scheduled jobs cannot be canceled.");
        if (old.scheduledDate() == null) return old;
        jobs.cancelSchedule(quote);
        jobs.history(quote, old.status(), "Schedule canceled for " + old.scheduledDate() + " through " + old.endDate()
            + ", daily " + old.startTime() + "–" + old.endTime() + ". Job retained for scheduling again.");
        return jobs.find(quote).orElseThrow();
    }

    private static void validate(ScheduleJobRequest r) {
        if (r == null || r.scheduledDate() == null || r.scheduledDate().getYear() < 1
                || r.scheduledDate().getYear() > 9999 || r.durationDays() == null
                || r.durationDays() < 1 || r.durationDays() > 365
                || r.scheduledDate().plusDays(r.durationDays() - 1).getYear() > 9999)
            throw new IllegalArgumentException("Choose a valid start date and 1–365 consecutive calendar days.");
        if (r.startTime() == null || r.endTime() == null || !r.endTime().isAfter(r.startTime())
                || r.startTime().getSecond() != 0 || r.endTime().getSecond() != 0
                || r.startTime().getNano() != 0 || r.endTime().getNano() != 0)
            throw new IllegalArgumentException("Enter daily start and end times in whole minutes; end must be later on the same day.");
        if (r.version() == null || r.version() < 0)
            throw new IllegalArgumentException("Load the job's current schedule version before saving.");
    }
    public static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
