package com.homeimprove.backend.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A contract between a contractor and a customer. The contractor signs first,
 * then the customer.
 *
 * When the server has a DocuSeal API key, signing happens in DocuSeal and the
 * two signing URLs are stored here. They are secrets: anyone holding one can
 * sign as that party, so they never leave the server except to the party they
 * belong to, and only when it is their turn. Without a key, each party signs
 * by typing the full name on their account.
 */
@Entity
@Table(name = "contracts")
public class Contract {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long contractorId;
    private Long customerId;
    /** The quote this contract was built from, if any. */
    private Long quoteId;
    private String projectName;
    private String contractorName;
    private String customerName;
    private String description;
    private BigDecimal cost;
    private LocalDate startDate;
    private LocalDate endDate;
    /** One term per line. */
    private String terms;
    private String status;

    private String contractorSignature;
    private String customerSignature;
    /** Set only for contracts signed through DocuSeal. */
    private Long docusealSubmissionId;
    private String contractorSigningUrl;
    private String customerSigningUrl;
    private Instant contractorSignedAt;
    private Instant customerSignedAt;
    private Instant createdAt;

    /** Where signing stands. */
    public static final String AWAITING_CONTRACTOR = "awaiting_contractor";
    public static final String AWAITING_CUSTOMER = "awaiting_customer";
    public static final String SIGNED = "signed";
    public static final String DECLINED = "declined";

    @PrePersist
    void applyDefaults() {
        if (createdAt == null) createdAt = Instant.now();
        if (status == null) status = AWAITING_CONTRACTOR;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getContractorId() { return contractorId; }
    public void setContractorId(Long contractorId) { this.contractorId = contractorId; }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public Long getQuoteId() { return quoteId; }
    public void setQuoteId(Long quoteId) { this.quoteId = quoteId; }

    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }

    public String getContractorName() { return contractorName; }
    public void setContractorName(String contractorName) { this.contractorName = contractorName; }

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public BigDecimal getCost() { return cost; }
    public void setCost(BigDecimal cost) { this.cost = cost; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public String getTerms() { return terms; }
    public void setTerms(String terms) { this.terms = terms; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getContractorSignature() { return contractorSignature; }
    public void setContractorSignature(String signature) { this.contractorSignature = signature; }

    public String getCustomerSignature() { return customerSignature; }
    public void setCustomerSignature(String signature) { this.customerSignature = signature; }

    public Long getDocusealSubmissionId() { return docusealSubmissionId; }
    public void setDocusealSubmissionId(Long docusealSubmissionId) { this.docusealSubmissionId = docusealSubmissionId; }

    public String getContractorSigningUrl() { return contractorSigningUrl; }
    public void setContractorSigningUrl(String contractorSigningUrl) { this.contractorSigningUrl = contractorSigningUrl; }

    public String getCustomerSigningUrl() { return customerSigningUrl; }
    public void setCustomerSigningUrl(String customerSigningUrl) { this.customerSigningUrl = customerSigningUrl; }

    public boolean usesDocuseal() { return docusealSubmissionId != null; }

    public Instant getContractorSignedAt() { return contractorSignedAt; }
    public void setContractorSignedAt(Instant contractorSignedAt) { this.contractorSignedAt = contractorSignedAt; }

    public Instant getCustomerSignedAt() { return customerSignedAt; }
    public void setCustomerSignedAt(Instant customerSignedAt) { this.customerSignedAt = customerSignedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
