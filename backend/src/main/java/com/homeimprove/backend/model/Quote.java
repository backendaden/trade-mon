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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A contractor's quote (quotes): job title, description, price, estimated days and hours, start
 * date, and status. "sent" until the customer answers, then "accepted" or "declined". A quote
 * usually answers a project request but can also be sent straight to a customer.
 */
@Entity
@Table(name = "quotes")
public class Quote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "id", nullable = false)
    private Long id;

    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "contractor_id", nullable = false)
    private Long contractorId;
    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "customer_id", nullable = false)
    private Long customerId;
    /** Null for quotes sent straight to a customer, before project requests existed. */
    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "project_request_id", nullable = true)
    private Long projectRequestId;
    @Column(name = "job_title", nullable = false, length = 100)
    private String jobTitle;
    @Column(name = "description", nullable = false, length = 1000)
    private String description;
    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;
    @Column(name = "estimated_days", nullable = false)
    private Integer estimatedDays;
    @Column(name = "hours", nullable = true)
    private Integer hours;
    @Column(name = "start_date", nullable = true)
    private LocalDate startDate;
    /** Contract terms, one per line, used to build the contract when the customer accepts. Null on quotes from before this was added. */
    @Column(name = "terms", nullable = true, length = 4000)
    private String terms;
    @Column(name = "status", nullable = false, length = 20)
    private String status;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Where the quote stands with the customer. */
    public static final String SENT = "sent";
    public static final String ACCEPTED = "accepted";
    public static final String DECLINED = "declined";

    @PrePersist
    void applyDefaults() {
        if (createdAt == null) createdAt = Instant.now();
        if (status == null) status = SENT;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getContractorId() { return contractorId; }
    public void setContractorId(Long contractorId) { this.contractorId = contractorId; }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public Integer getEstimatedDays() { return estimatedDays; }
    public void setEstimatedDays(Integer estimatedDays) { this.estimatedDays = estimatedDays; }

    public Long getProjectRequestId() { return projectRequestId; }
    public void setProjectRequestId(Long projectRequestId) { this.projectRequestId = projectRequestId; }

    public Integer getHours() { return hours; }
    public void setHours(Integer hours) { this.hours = hours; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public String getTerms() { return terms; }
    public void setTerms(String terms) { this.terms = terms; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
