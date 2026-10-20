package com.homeimprove.backend.model;

/** What a client may send when opening a project request. */
public class ProjectRequestRequest {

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
