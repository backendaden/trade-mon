package com.homeimprove.backend.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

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
