package com.homeimprove.backend.model;

import java.time.LocalTime;

/** One weekly slot, identified by contractor and day, matching the existing composite key. */
public record ContractorAvailability(Long contractorId, String dayOfWeek, boolean isAvailable,
                                     LocalTime startTime, LocalTime endTime) {}
