package com.homeimprove.backend.model;
import java.time.LocalDate;
import java.time.LocalTime;

/** id is always the accepted quote id, even before a schedule exists. */
public record ScheduledJob(long id, long contractorId, long customerId, String title,
        String contractorUsername, String customerUsername, String trade, LocalDate scheduledDate,
        LocalDate endDate, LocalTime startTime, LocalTime endTime, int durationDays,
        Integer durationMinutes, long version, String status) {}
