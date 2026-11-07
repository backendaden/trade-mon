package com.homeimprove.backend.model;

/**
 * What a contractor may send to create a contract. No contractor id, id,
 * status, signing URLs or signed dates: the contractor comes from the login
 * session and the server sets the rest. The customer is named by username
 * and looked up on the server.
 */
public class ContractRequest {

    private Long quoteId;
    private String customerUsername;
    private String projectName;
    private String contractorName;
    private String customerName;
    private String description;
    private String cost;
    private String startDate;
    private String endDate;
    private String terms;


    public Long getQuoteId() { return quoteId; }
    public void setQuoteId(Long quoteId) { this.quoteId = quoteId; }

    public String getCustomerUsername() { return customerUsername; }
    public void setCustomerUsername(String customerUsername) { this.customerUsername = customerUsername; }

    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }

    public String getContractorName() { return contractorName; }
    public void setContractorName(String contractorName) { this.contractorName = contractorName; }

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCost() { return cost; }
    public void setCost(String cost) { this.cost = cost; }

    public String getStartDate() { return startDate; }
    public void setStartDate(String startDate) { this.startDate = startDate; }

    public String getEndDate() { return endDate; }
    public void setEndDate(String endDate) { this.endDate = endDate; }

    public String getTerms() { return terms; }
    public void setTerms(String terms) { this.terms = terms; }
}
