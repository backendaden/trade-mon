package com.homeimprove.backend.model;

import java.util.List;
import java.util.Map;

/**
 * One ranked contractor in a matching run: who they are, what was measured (distance, skills,
 * experience, reviews, track record, free days), the 0 to 100 score for each criterion, the
 * weighted points each added, the overall score, their rank and a plain-English explanation.
 * Sent as JSON to the Matches page and written to the match history files.
 */
public class MatchResult {

    private Long contractorId;
    private String username;
    private String trade;
    private String serviceArea;
    private Integer experienceYears;
    /** The plain average of this contractor's stars, or null when there are no reviews yet. */
    private Double averageRating;
    private Double matchScore;

    // Whether the contractor provided each credential. Flags only: the numbers
    // themselves are not sent, and none of them are verified by TRADE-MON.
    private boolean licenseProvided;
    private boolean insuranceProvided;
    private boolean registrationProvided;
    private List<Long> workPhotoIds;

    // What the contractor says they are good at, and which of those the project's description mentions.
    private List<String> skills;
    private List<String> matchedSkills;

    // How the score was made. All of these come from MatchingService.
    /** Position in the results the customer is looking at (1 = best). */
    private Integer rank;
    /** Miles between the customer's ZIP and the contractor's service area, when both ZIPs are known. */
    private Double distanceMiles;
    /** True when a ZIP had no known location and distance was estimated from the ZIP numbers. */
    private boolean distanceEstimated;
    private Integer reviewCount;
    /** Quotes this contractor has had accepted on TRADE-MON. */
    private Integer acceptedJobs;
    /** Each criterion's own score, 0 to 100, before weighting. */
    private Map<String, Double> criterionScores;
    /** Each criterion's weighted points. They add up to matchScore (give or take rounding). */
    private Map<String, Double> scoreContributions;
    /** One plain-English sentence on why this contractor ranked where they did. */
    private String explanation;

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

    public List<String> getSkills() { return skills; }
    public void setSkills(List<String> skills) { this.skills = skills; }

    public List<String> getMatchedSkills() { return matchedSkills; }
    public void setMatchedSkills(List<String> matchedSkills) { this.matchedSkills = matchedSkills; }

    public Integer getRank() { return rank; }
    public void setRank(Integer rank) { this.rank = rank; }

    public Double getDistanceMiles() { return distanceMiles; }
    public void setDistanceMiles(Double distanceMiles) { this.distanceMiles = distanceMiles; }

    public boolean isDistanceEstimated() { return distanceEstimated; }
    public void setDistanceEstimated(boolean distanceEstimated) { this.distanceEstimated = distanceEstimated; }

    public Integer getReviewCount() { return reviewCount; }
    public void setReviewCount(Integer reviewCount) { this.reviewCount = reviewCount; }

    public Integer getAcceptedJobs() { return acceptedJobs; }
    public void setAcceptedJobs(Integer acceptedJobs) { this.acceptedJobs = acceptedJobs; }

    public Map<String, Double> getCriterionScores() { return criterionScores; }
    public void setCriterionScores(Map<String, Double> criterionScores) { this.criterionScores = criterionScores; }

    public Map<String, Double> getScoreContributions() { return scoreContributions; }
    public void setScoreContributions(Map<String, Double> scoreContributions) { this.scoreContributions = scoreContributions; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    /** Free working days in the two weeks from the customer's start date. */
    private Integer freeDays;
    /** First free working day in that window, as yyyy-MM-dd, or null when fully scheduled. */
    private String nextAvailableDate;
    /** False when the contractor never set weekly hours, so Monday to Friday was assumed. */
    private boolean availabilitySet;

    public Integer getFreeDays() { return freeDays; }
    public void setFreeDays(Integer freeDays) { this.freeDays = freeDays; }

    public String getNextAvailableDate() { return nextAvailableDate; }
    public void setNextAvailableDate(String nextAvailableDate) { this.nextAvailableDate = nextAvailableDate; }

    public boolean isAvailabilitySet() { return availabilitySet; }
    public void setAvailabilitySet(boolean availabilitySet) { this.availabilitySet = availabilitySet; }

    /** 0-100 from what reviews say about the work and the work photos posted; null when not rated (scored as a neutral 50). */
    private Integer workmanshipScore;
    private String workmanshipNotes;

    public Integer getWorkmanshipScore() { return workmanshipScore; }
    public void setWorkmanshipScore(Integer workmanshipScore) { this.workmanshipScore = workmanshipScore; }
    public String getWorkmanshipNotes() { return workmanshipNotes; }
    public void setWorkmanshipNotes(String workmanshipNotes) { this.workmanshipNotes = workmanshipNotes; }
}
