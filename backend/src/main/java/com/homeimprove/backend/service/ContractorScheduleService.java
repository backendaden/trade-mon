package com.homeimprove.backend.service;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * A contractor's availability: weekly working hours and days off, with full create, read,
 * update and delete.
 *
 * Every change takes the contractor lock first and is refused if it would leave an
 * already scheduled job outside working hours or on a day off, so existing schedules
 * never break. Matching reads the same data (see AvailabilityService).
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class ContractorScheduleService {
    private static final List<String> DAYS = List.of("mon", "tue", "wed", "thu", "fri", "sat", "sun");
    private final UserRepository users;
    private final ScheduledJobRepository jobs;
    private final ContractorAvailabilityRepository availability;
    private final ContractorTimeOffRepository timeOff;

    public ContractorScheduleService(UserRepository users, ContractorAvailabilityRepository availability,
                                     ContractorTimeOffRepository timeOff, ScheduledJobRepository jobs) {
        this.jobs = jobs;
        this.users = users;
        this.availability = availability;
        this.timeOff = timeOff;
    }

    private void requireContractor(Long id) {
        if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in to manage your schedule.");
        var user = users.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That account no longer exists. Log in again."));
        if (!"contractor".equalsIgnoreCase(user.getRole()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only contractors can manage availability and days off.");
    }

    @Transactional(readOnly = true)
    public List<ContractorAvailability> listAvailability(Long id) {
        requireContractor(id);
        return availability.findByContractorId(id);
    }

    @Transactional(readOnly = true)
    public ContractorAvailability getAvailability(Long id, String day) {
        requireContractor(id);
        return availability.find(id, validDay(day)).orElseThrow(ContractorScheduleService::missing);
    }

    public ContractorAvailability createAvailability(Long id, ContractorAvailabilityRequest request) {
        requireContractor(id);
        jobs.lockContractor(id);
        if (request == null) throw new IllegalArgumentException("Availability is required.");
        var slot = validSlot(id, validDay(request.dayOfWeek()), request);
        if (availability.find(id, slot.dayOfWeek()).isPresent()) throw duplicate();
        checkWorkingHours(id, slot);
        if (availability.insert(slot) == 0) throw duplicate();
        return slot;
    }

    public ContractorAvailability updateAvailability(Long id, String day, ContractorAvailabilityRequest request) {
        requireContractor(id);
        jobs.lockContractor(id);
        var slot = validSlot(id, validDay(day), request);
        if (availability.find(id, slot.dayOfWeek()).isEmpty()) throw missing();
        checkWorkingHours(id, slot);
        if (availability.update(slot) == 0) throw missing();
        return slot;
    }

    public void deleteAvailability(Long id, String day) {
        requireContractor(id);
        jobs.lockContractor(id);
        if (availability.find(id, validDay(day)).isEmpty()) throw missing();
        checkWorkingHours(id, new ContractorAvailability(id, day, false, null, null));
        if (availability.delete(id, validDay(day)) == 0) throw missing();
    }

    @Transactional(readOnly = true)
    public List<ContractorTimeOff> listTimeOff(Long id) {
        requireContractor(id);
        return timeOff.findByContractorId(id);
    }

    @Transactional(readOnly = true)
    public ContractorTimeOff getTimeOff(Long id, LocalDate date) {
        requireContractor(id);
        return timeOff.find(id, validDate(date)).orElseThrow(ContractorScheduleService::missing);
    }

    public ContractorTimeOff createTimeOff(Long id, ContractorTimeOffRequest request) {
        requireContractor(id);
        jobs.lockContractor(id);
        var day = new ContractorTimeOff(id, requestDate(request));
        if (timeOff.find(id, day.offDate()).isPresent()) throw duplicate();
        checkTimeOff(id, day.offDate());
        if (timeOff.insert(day) == 0) throw duplicate();
        return day;
    }

    public ContractorTimeOff updateTimeOff(Long id, LocalDate oldDate, ContractorTimeOffRequest request) {
        requireContractor(id);
        jobs.lockContractor(id);
        validDate(oldDate);
        LocalDate date = requestDate(request);
        if (timeOff.find(id, oldDate).isEmpty()) throw missing();
        checkTimeOff(id, date);
        try {
            if (timeOff.update(id, oldDate, date) == 0) throw missing();
        } catch (DuplicateKeyException e) {
            // The composite primary key also protects concurrent date changes.
            throw duplicate();
        }
        return new ContractorTimeOff(id, date);
    }

    public void deleteTimeOff(Long id, LocalDate date) {
        requireContractor(id);
        jobs.lockContractor(id);
        if (timeOff.delete(id, validDate(date)) == 0) throw missing();
    }

    // Called only after the shared contractor lock, and before any mutation.
    // Every saved reservation is protected, including multi-day and historical jobs.
    private void checkWorkingHours(Long id, ContractorAvailability slot) {
        int weekday = DAYS.indexOf(slot.dayOfWeek()) + 1;
        rejectAffected(id, job -> {
            LocalDate firstMatchingDay = job.scheduledDate().plusDays(
                Math.floorMod(weekday - job.scheduledDate().getDayOfWeek().getValue(), 7));
            return !firstMatchingDay.isAfter(job.endDate()) && (!slot.isAvailable()
                || job.startTime().isBefore(slot.startTime()) || job.endTime().isAfter(slot.endTime()));
        }, "Cannot change " + slot.dayOfWeek() + " availability or working hours");
    }

    private void checkTimeOff(Long id, LocalDate date) {
        rejectAffected(id, job -> !date.isBefore(job.scheduledDate()) && !date.isAfter(job.endDate()),
            "Cannot mark " + date + " as a day off or vacation");
    }

    private void rejectAffected(Long id, Predicate<ScheduledJobRepository.Reservation> conflicts, String action) {
        String affected = jobs.reservations(id).stream().filter(conflicts).map(job ->
            "\"" + job.title() + "\" (quote #" + job.quoteId() + ", " + job.scheduledDate() + " through "
                + job.endDate() + ", daily " + job.startTime() + "–" + job.endTime() + ")")
            .collect(Collectors.joining("; "));
        if (!affected.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,
            action + ". Conflicts with scheduled jobs: " + affected + ". Existing schedules have not changed.");
    }

    private static String validDay(String day) {
        if (day == null || !DAYS.contains(day))
            throw new IllegalArgumentException("Choose a day: mon, tue, wed, thu, fri, sat or sun.");
        return day;
    }

    private static ContractorAvailability validSlot(Long id, String day, ContractorAvailabilityRequest request) {
        if (request == null || request.isAvailable() == null)
            throw new IllegalArgumentException("Specify isAvailable as true or false.");
        if (request.dayOfWeek() != null && !day.equals(request.dayOfWeek()))
            throw new IllegalArgumentException("The body day must match the URL day.");
        LocalTime start = request.startTime(), end = request.endTime();
        if (request.isAvailable() || start != null || end != null) {
            if (start == null || end == null || !end.isAfter(start))
                throw new IllegalArgumentException("Provide both working hours, with endTime later than startTime on the same day.");
            // PostgreSQL TIME stores microseconds; avoid rounding across midnight or collapsing a range.
            if (start.getNano() % 1000 != 0 || end.getNano() % 1000 != 0)
                throw new IllegalArgumentException("Working hours support at most six fractional second digits.");
        }
        return new ContractorAvailability(id, day, request.isAvailable(), start, end);
    }

    private static LocalDate requestDate(ContractorTimeOffRequest request) {
        return validDate(request == null ? null : request.offDate());
    }

    private static LocalDate validDate(LocalDate date) {
        // Past dates remain valid so existing history can be retrieved, corrected or removed.
        if (date == null || date.getYear() < 1 || date.getYear() > 9999)
            throw new IllegalArgumentException("Provide a valid date between 0001-01-01 and 9999-12-31.");
        return date;
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "That schedule record was not found.");
    }
    private static ResponseStatusException duplicate() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "A schedule record already exists for that day or date.");
    }
}
