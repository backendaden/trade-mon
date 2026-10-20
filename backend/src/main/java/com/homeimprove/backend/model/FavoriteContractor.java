package com.homeimprove.backend.model;

/**
 * A saved contractor as the favorites list shows it. Same shape as MatchResult
 * minus the match score, which only means something inside a search.
 */
public class FavoriteContractor {

    private Long favoriteId;
    private Long contractorId;
    private String username;
    private String trade;
    private String serviceArea;
    private Integer experienceYears;
    private Double averageRating;

    public Long getFavoriteId() { return favoriteId; }
    public void setFavoriteId(Long favoriteId) { this.favoriteId = favoriteId; }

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
}
