package com.homeimprove.backend.model;

import java.time.LocalTime;

/** Ownership always comes from the authenticated session. */
public record ContractorAvailabilityRequest(String dayOfWeek, Boolean isAvailable,
                                            LocalTime startTime, LocalTime endTime) {}
