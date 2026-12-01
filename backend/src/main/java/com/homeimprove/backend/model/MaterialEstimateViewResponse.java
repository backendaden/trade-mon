package com.homeimprove.backend.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * What the Past estimates page receives for one estimate: each material with its line total
 * (quantity x unit cost, rounded to cents) and the estimate's total.
 */
public record MaterialEstimateViewResponse(Long id, Long projectRequestId, Long contractorId, List<Material> materials,
                                           BigDecimal totalCost) {
    public record Material(String name, BigDecimal quantity, BigDecimal unitCost, String description,
                           BigDecimal lineTotal) {}

    public static MaterialEstimateViewResponse from(MaterialEstimate estimate) {
        var materials = estimate.getMaterials().stream().map(item -> new Material(
                item.getName(), item.getQuantity(), item.getUnitCost(), item.getDescription(),
                item.getQuantity().multiply(item.getUnitCost()).setScale(2, RoundingMode.HALF_UP)
        )).toList();
        return new MaterialEstimateViewResponse(estimate.getId(), estimate.getProjectRequestId(), estimate.getContractorId(),
                materials, estimate.getTotalCost());
    }
}
