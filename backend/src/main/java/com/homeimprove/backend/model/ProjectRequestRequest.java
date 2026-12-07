package com.homeimprove.backend.model;

/** What a client may send when opening a project request. */
public class ProjectRequestRequest {
    private java.util.List<String> photos = new java.util.ArrayList<>();
    public java.util.List<String> getPhotos() { return photos; }
    public void setPhotos(java.util.List<String> photos) { this.photos = photos; }

    /** "How I want it to look" photos; photos are the space as it is now. */
    private java.util.List<String> inspirationPhotos = new java.util.ArrayList<>();
    public java.util.List<String> getInspirationPhotos() { return inspirationPhotos; }
    public void setInspirationPhotos(java.util.List<String> inspirationPhotos) { this.inspirationPhotos = inspirationPhotos; }


    private Long customerId;
    private String trade;
    private String description;
    private String location;

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public String getTrade() { return trade; }
    public void setTrade(String trade) { this.trade = trade; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
}
