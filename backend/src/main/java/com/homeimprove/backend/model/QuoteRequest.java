package com.homeimprove.backend.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What a client may send when submitting a quote. Deliberately separate from the
 * Quote entity so a request cannot set id, createdAt, or customerId directly:
 * the customer is resolved from the username server-side.
 */
public class QuoteRequest {

    private Long contractorId;
    private Long projectRequestId;
    private String customerUsername;
    private String jobTitle;
    private String description;
    private BigDecimal price;
    private Integer estimatedDays;
    private Integer hours;
    private LocalDate startDate;
    private String terms;

    public Long getContractorId() { return contractorId; }
    public void setContractorId(Long contractorId) { this.contractorId = contractorId; }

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

    public Long getProjectRequestId() { return projectRequestId; }
    public void setProjectRequestId(Long projectRequestId) { this.projectRequestId = projectRequestId; }

    public Integer getHours() { return hours; }
    public void setHours(Integer hours) { this.hours = hours; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public String getTerms() { return terms; }
    public void setTerms(String terms) { this.terms = terms; }
}
