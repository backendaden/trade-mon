package com.homeimprove.backend.model;

import java.time.LocalDate;

/**
 * The JSON body for adding or moving a day off: just the date.
 */
public record ContractorTimeOffRequest(LocalDate offDate) {}
