package com.homeimprove.backend.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * What the API returns for a quote. Carries the usernames the UI needs so it
 * does not have to look users up, and never carries a password.
 */
public class QuoteResponse {

    private MaterialEstimateViewResponse materialEstimate;
    public MaterialEstimateViewResponse getMaterialEstimate() { return materialEstimate; }
    public void setMaterialEstimate(MaterialEstimateViewResponse value) { materialEstimate = value; }
    private Long id;
    private Long contractorId;
    private String contractorUsername;
    private String contractorTrade;
    private Double contractorRating;
    private Long customerId;
    private String customerUsername;
    private String jobTitle;
    private String description;
    private BigDecimal price;
    private Integer estimatedDays;
    private Integer hours;
    private LocalDate startDate;
    private String terms;
    private String status;
    private Long projectRequestId;
    private String projectTitle;
    private Instant createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getContractorId() { return contractorId; }
    public void setContractorId(Long contractorId) { this.contractorId = contractorId; }

    public String getContractorUsername() { return contractorUsername; }
    public void setContractorUsername(String contractorUsername) { this.contractorUsername = contractorUsername; }

    public String getContractorTrade() { return contractorTrade; }
    public void setContractorTrade(String contractorTrade) { this.contractorTrade = contractorTrade; }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public String getCustomerUsername() { return customerUsername; }
    public void setCustomerUsername(String customerUsername) { this.customerUsername = customerUsername; }

    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public Integer getEstimatedDays() { return estimatedDays; }
    public void setEstimatedDays(Integer estimatedDays) { this.estimatedDays = estimatedDays; }

    public Double getContractorRating() { return contractorRating; }
    public void setContractorRating(Double contractorRating) { this.contractorRating = contractorRating; }

    public Integer getHours() { return hours; }
    public void setHours(Integer hours) { this.hours = hours; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public String getTerms() { return terms; }
    public void setTerms(String terms) { this.terms = terms; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Long getProjectRequestId() { return projectRequestId; }
    public void setProjectRequestId(Long projectRequestId) { this.projectRequestId = projectRequestId; }

    public String getProjectTitle() { return projectTitle; }
    public void setProjectTitle(String projectTitle) { this.projectTitle = projectTitle; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
