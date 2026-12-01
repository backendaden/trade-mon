package com.homeimprove.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/**
 * One line of a material estimate: material name, quantity, unit cost and an optional
 * description. Stored in material_estimate_items as part of its estimate.
 */
@Embeddable
public class MaterialEstimateItem {
    @Column(nullable = false, length = 100)
    private String name;
    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal quantity;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal unitCost;
    @Column(length = 1000)
    private String description;

    protected MaterialEstimateItem() {}
    public MaterialEstimateItem(String name, BigDecimal quantity, BigDecimal unitCost, String description) {
        this.name = name;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.description = description;
    }
    public String getName() { return name; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitCost() { return unitCost; }
    public String getDescription() { return description; }
}
