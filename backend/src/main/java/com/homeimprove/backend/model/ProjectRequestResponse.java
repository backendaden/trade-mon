package com.homeimprove.backend.model;

import java.time.Instant;

/** A project request as the API returns it, with the counts a list view needs. */
public class ProjectRequestResponse {
    private java.util.List<String> photos = new java.util.ArrayList<>();
    public java.util.List<String> getPhotos() { return photos; }
    public void setPhotos(java.util.List<String> photos) { this.photos = photos; }

    /** "How I want it to look" photos; photos are the space as it is now. */
    private java.util.List<String> inspirationPhotos = new java.util.ArrayList<>();
    public java.util.List<String> getInspirationPhotos() { return inspirationPhotos; }
    public void setInspirationPhotos(java.util.List<String> inspirationPhotos) { this.inspirationPhotos = inspirationPhotos; }

    /** Rough materials list and cost range; JSON built by the server, sent as an object (null when none). */
    private String roughMaterials;
    @com.fasterxml.jackson.annotation.JsonRawValue
    public String getRoughMaterials() { return roughMaterials; }
    public void setRoughMaterials(String roughMaterials) { this.roughMaterials = roughMaterials; }


    private Long id;
    private Long customerId;
    private String customerUsername;
    private String trade;
    private String description;
    private String location;
    private String status;
    private Instant createdAt;
    private int quoteCount;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public String getCustomerUsername() { return customerUsername; }
    public void setCustomerUsername(String customerUsername) { this.customerUsername = customerUsername; }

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

    public int getQuoteCount() { return quoteCount; }
    public void setQuoteCount(int quoteCount) { this.quoteCount = quoteCount; }
}
