package com.homeimprove.backend.model;

import java.time.LocalDate;

/** A day off, identified by contractor and date; there is no synthetic id in the schema. */
public record ContractorTimeOff(Long contractorId, LocalDate offDate) {}
