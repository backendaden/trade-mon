package com.homeimprove.backend.model;

import java.math.BigDecimal;
import java.util.List;

/** Only input fields: identity and totals are supplied by the server. */
public record MaterialEstimateRequest(Long projectRequestId, List<Material> materials) {
    public record Material(String name, BigDecimal quantity, BigDecimal unitCost, String description) {}
}
