package com.homeimprove.backend.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "material_estimates")
public class MaterialEstimate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long contractorId;
    private Long projectRequestId;
    @Column(precision = 14, scale = 2)
    private BigDecimal totalCost;
    private Instant createdAt;

    @ElementCollection
    @CollectionTable(name = "material_estimate_items", joinColumns = @JoinColumn(name = "estimate_id"))
    @OrderColumn(name = "item_index")
    private List<MaterialEstimateItem> materials = new ArrayList<>();

    @PrePersist
    void applyDefaults() { if (createdAt == null) createdAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getContractorId() { return contractorId; }
    public void setContractorId(Long value) { contractorId = value; }
    public Long getProjectRequestId() { return projectRequestId; }
    public void setProjectRequestId(Long value) { projectRequestId = value; }
    public BigDecimal getTotalCost() { return totalCost; }
    public void setTotalCost(BigDecimal value) { totalCost = value; }
    public Instant getCreatedAt() { return createdAt; }
    public List<MaterialEstimateItem> getMaterials() { return materials; }
}
