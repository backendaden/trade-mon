package com.homeimprove.backend.model;
import java.time.LocalDate;
import java.time.LocalTime;

/** version=0 creates; an existing schedule requires its last read version. */
public record ScheduleJobRequest(LocalDate scheduledDate, LocalTime startTime, LocalTime endTime,
                                 Integer durationDays, Long version) {}
