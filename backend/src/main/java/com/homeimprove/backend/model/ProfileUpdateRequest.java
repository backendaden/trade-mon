package com.homeimprove.backend.model;

import java.util.List;

/**
 * What a client may send to edit a profile. Username, password and role cannot be changed here. Existing email and phone
 * are preserved; older accounts can fill their missing contact fields.
 */
public class ProfileUpdateRequest {

    private String serviceArea;
    private String email;
    private String phone;
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    // Trade, experience and skills are contractor-only; bio is available to all.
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
