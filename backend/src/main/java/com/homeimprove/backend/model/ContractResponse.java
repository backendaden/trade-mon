package com.homeimprove.backend.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A contract as the two parties see it. Never carries the DocuSeal signing URLs. */
public class ContractResponse {

    private Long id;
    private Long contractorId;
    private Long customerId;
    private String contractorUsername;
    private String customerUsername;
    private Long quoteId;
    private String projectName;
    private String contractorName;
    private String customerName;
    private String description;
    private BigDecimal cost;
    private LocalDate startDate;
    private LocalDate endDate;
    private List<String> terms;
    private String status;
    private String contractorSignature;
    private String customerSignature;
    /** "docuseal" when signed in DocuSeal's form, "typed" when signed by typing a name. */
    private String signingMethod;
    private Instant contractorSignedAt;
    private Instant customerSignedAt;
    private Instant createdAt;
    /** True when the person asking is the one who needs to sign next. */
    private boolean yourTurn;

    public static ContractResponse from(Contract contract, String contractorUsername, String customerUsername,
                                        boolean yourTurn) {
        ContractResponse response = new ContractResponse();
        response.id = contract.getId();
        response.contractorId = contract.getContractorId();
        response.customerId = contract.getCustomerId();
        response.contractorUsername = contractorUsername;
        response.customerUsername = customerUsername;
        response.quoteId = contract.getQuoteId();
        response.projectName = contract.getProjectName();
        response.contractorName = contract.getContractorName();
        response.customerName = contract.getCustomerName();
        response.description = contract.getDescription();
        response.cost = contract.getCost();
        response.startDate = contract.getStartDate();
        response.endDate = contract.getEndDate();
        response.terms = contract.getTerms() == null ? List.of() : contract.getTerms().lines().toList();
        response.contractorSignature = contract.getContractorSignature();
        response.customerSignature = contract.getCustomerSignature();
        response.signingMethod = contract.usesDocuseal() ? "docuseal" : "typed";
        response.status = contract.getStatus();
        response.contractorSignedAt = contract.getContractorSignedAt();
        response.customerSignedAt = contract.getCustomerSignedAt();
        response.createdAt = contract.getCreatedAt();
        response.yourTurn = yourTurn;
        return response;
    }

    public Long getId() { return id; }
    public Long getContractorId() { return contractorId; }
    public Long getCustomerId() { return customerId; }
    public String getContractorUsername() { return contractorUsername; }
    public String getCustomerUsername() { return customerUsername; }
    public Long getQuoteId() { return quoteId; }
    public String getProjectName() { return projectName; }
    public String getContractorName() { return contractorName; }
    public String getCustomerName() { return customerName; }
    public String getDescription() { return description; }
    public BigDecimal getCost() { return cost; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public List<String> getTerms() { return terms; }
    public String getContractorSignature() { return contractorSignature; }
    public String getCustomerSignature() { return customerSignature; }
    public String getSigningMethod() { return signingMethod; }
    public String getStatus() { return status; }
    public Instant getContractorSignedAt() { return contractorSignedAt; }
    public Instant getCustomerSignedAt() { return customerSignedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isYourTurn() { return yourTurn; }
}
