package com.homeimprove.backend.model;

/** What a client may send when saving or removing a favorite contractor. */
public class FavoriteRequest {

    private Long customerId;
    private Long contractorId;

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public Long getContractorId() { return contractorId; }
    public void setContractorId(Long contractorId) { this.contractorId = contractorId; }
}
