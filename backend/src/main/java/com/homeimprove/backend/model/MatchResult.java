package com.homeimprove.backend.model;

import java.util.List;

public class MatchResult {

    private Long contractorId;
    private String username;
    private String trade;
    private String serviceArea;
    private Integer experienceYears;
    private Double averageRating;
    private Double matchScore;

    // Whether the contractor provided each credential. Flags only: the numbers
    // themselves are not sent, and none of them are verified by TRADE-MON.
    private boolean licenseProvided;
    private boolean insuranceProvided;
    private boolean registrationProvided;
    private List<Long> workPhotoIds;

    public Long getContractorId() { return contractorId; }
    public void setContractorId(Long contractorId) { this.contractorId = contractorId; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getTrade() { return trade; }
    public void setTrade(String trade) { this.trade = trade; }

    public String getServiceArea() { return serviceArea; }
    public void setServiceArea(String serviceArea) { this.serviceArea = serviceArea; }

    public Integer getExperienceYears() { return experienceYears; }
    public void setExperienceYears(Integer experienceYears) { this.experienceYears = experienceYears; }

    public Double getAverageRating() { return averageRating; }
    public void setAverageRating(Double averageRating) { this.averageRating = averageRating; }

    public Double getMatchScore() { return matchScore; }
    public void setMatchScore(Double matchScore) { this.matchScore = matchScore; }

    public boolean isLicenseProvided() { return licenseProvided; }
    public void setLicenseProvided(boolean licenseProvided) { this.licenseProvided = licenseProvided; }

    public boolean isInsuranceProvided() { return insuranceProvided; }
    public void setInsuranceProvided(boolean insuranceProvided) { this.insuranceProvided = insuranceProvided; }

    public boolean isRegistrationProvided() { return registrationProvided; }
    public void setRegistrationProvided(boolean registrationProvided) { this.registrationProvided = registrationProvided; }

    public List<Long> getWorkPhotoIds() { return workPhotoIds; }
    public void setWorkPhotoIds(List<Long> workPhotoIds) { this.workPhotoIds = workPhotoIds; }
}
