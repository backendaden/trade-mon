package com.homeimprove.backend.model;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A customer's project request (project_requests): the trade needed, a description, the ZIP code,
 * up to four photos, and a status. It is "open" while it takes quotes and "awarded" once a
 * quote is accepted.
 */
@Entity
@Table(name = "project_requests")
public class ProjectRequest {

    /** A request takes quotes until one is accepted. */
    public static final String OPEN = "open";
    public static final String AWARDED = "awarded";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "id", nullable = false)
    private Long id;
    @jakarta.persistence.ElementCollection
    @jakarta.persistence.CollectionTable(name = "project_photos", joinColumns = @jakarta.persistence.JoinColumn(name = "project_id"))
    @jakarta.persistence.OrderColumn(name = "position")
    @Column(name = "data_url", columnDefinition = "text", nullable = false)
    private java.util.List<String> photos = new java.util.ArrayList<>();
    public java.util.List<String> getPhotos() { return photos; }
    public void setPhotos(java.util.List<String> photos) { this.photos = photos; }

    /** "How I want it to look" photos; {@link #photos} show the space as it is now. */
    @jakarta.persistence.ElementCollection
    @jakarta.persistence.CollectionTable(name = "project_inspiration_photos", joinColumns = @jakarta.persistence.JoinColumn(name = "project_id"))
    @jakarta.persistence.OrderColumn(name = "position")
    @Column(name = "data_url", columnDefinition = "text", nullable = false)
    private java.util.List<String> inspirationPhotos = new java.util.ArrayList<>();
    public java.util.List<String> getInspirationPhotos() { return inspirationPhotos; }
    public void setInspirationPhotos(java.util.List<String> inspirationPhotos) { this.inspirationPhotos = inspirationPhotos; }

    /** The rough materials list and cost range, as JSON; written only by ProjectRequestRepository.saveRoughMaterials. */
    @Column(name = "rough_materials", columnDefinition = "text", insertable = false, updatable = false)
    private String roughMaterials;
    public String getRoughMaterials() { return roughMaterials; }
    public void setRoughMaterials(String roughMaterials) { this.roughMaterials = roughMaterials; }


    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "customer_id", nullable = false)
    private Long customerId;
    @Column(name = "trade", nullable = false, length = 30)
    private String trade;
    @Column(name = "description", nullable = false, length = 1000)
    private String description;
    @Column(name = "location", nullable = false, length = 10)
    private String location;
    @Column(name = "status", nullable = false, length = 20)
    private String status;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void applyDefaults() {
        if (createdAt == null) createdAt = Instant.now();
        if (status == null) status = OPEN;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public String getTrade() { return trade; }
    public void setTrade(String trade) { this.trade = trade; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
