package com.homeimprove.backend.model;

import java.util.List;

/**
 * What a client may send to edit a profile. Username, password, email and role
 * are not here, so they cannot be changed through this request.
 */
public class ProfileUpdateRequest {

    private String serviceArea;

    // Contractors only
    private String trade;
    private Integer experienceYears;
    private List<String> skills;
    private String bio;

    public String getServiceArea() { return serviceArea; }
    public void setServiceArea(String serviceArea) { this.serviceArea = serviceArea; }

    public String getTrade() { return trade; }
    public void setTrade(String trade) { this.trade = trade; }

    public Integer getExperienceYears() { return experienceYears; }
    public void setExperienceYears(Integer experienceYears) { this.experienceYears = experienceYears; }

    public List<String> getSkills() { return skills; }
    public void setSkills(List<String> skills) { this.skills = skills; }

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
}
