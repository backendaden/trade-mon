package com.homeimprove.backend.model;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A contractor's itemized material estimate for one project (material_estimates), with its
 * line items ({@link MaterialEstimateItem}) and the total the server calculated from them.
 */
@Entity
@Table(name = "material_estimates")
public class MaterialEstimate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;
    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "contractor_id", nullable = false)
    private Long contractorId;
    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "project_request_id", nullable = false)
    private Long projectRequestId;
    @Column(name = "total_cost", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalCost;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @ElementCollection
    @CollectionTable(name = "material_estimate_items", joinColumns = @JoinColumn(name = "estimate_id", nullable = false))
    @OrderColumn(name = "item_index", nullable = false)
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
