package com.homeimprove.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Table;

/**
 * A TRADE-MON account, mapped to the users table. Role is "customer" or "contractor".
 * The trade, service area, experience, credentials, skills and bio fields are only used for
 * contractors. The password field holds a BCrypt hash and is never sent to the browser
 * (UserResponse leaves it out).
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;
    /** BCrypt hash. Older rows may still hold plaintext until their next login upgrades them. */
    private String password;
    private String role;
    private String fullName;
    private String email;
    private String phone;
    private String trade;
    private String serviceArea;
    private Integer experienceYears;

    // Optional contractor credentials. Self-reported, not verified by TRADE-MON.
    private String licenseNumber;
    private String insuranceCompany;
    private String insurancePolicy;
    private String businessRegistration;

    // Kinds of work the contractor is good at, comma separated, and a short bio. Both feed matching.
    private String skills;
    private String bio;

    // 0-100 from Claude's review of the contractor's work photos (WorkmanshipService); null until rated.
    // Written only by UserRepository.saveWorkmanship, so a profile save never overwrites a newer score.
    @Column(insertable = false, updatable = false)
    private Integer workmanshipScore;
    @Column(insertable = false, updatable = false)
    private String workmanshipNotes;

    public Integer getWorkmanshipScore() { return workmanshipScore; }
    public void setWorkmanshipScore(Integer workmanshipScore) { this.workmanshipScore = workmanshipScore; }
    public String getWorkmanshipNotes() { return workmanshipNotes; }
    public void setWorkmanshipNotes(String workmanshipNotes) { this.workmanshipNotes = workmanshipNotes; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getTrade() { return trade; }
    public void setTrade(String trade) { this.trade = trade; }

    public String getServiceArea() { return serviceArea; }
    public void setServiceArea(String serviceArea) { this.serviceArea = serviceArea; }

    public Integer getExperienceYears() { return experienceYears; }
    public void setExperienceYears(Integer experienceYears) { this.experienceYears = experienceYears; }

    public String getLicenseNumber() { return licenseNumber; }
    public void setLicenseNumber(String licenseNumber) { this.licenseNumber = licenseNumber; }

    public String getInsuranceCompany() { return insuranceCompany; }
    public void setInsuranceCompany(String insuranceCompany) { this.insuranceCompany = insuranceCompany; }

    public String getInsurancePolicy() { return insurancePolicy; }
    public void setInsurancePolicy(String insurancePolicy) { this.insurancePolicy = insurancePolicy; }

    public String getBusinessRegistration() { return businessRegistration; }
    public void setBusinessRegistration(String businessRegistration) { this.businessRegistration = businessRegistration; }

    public String getSkills() { return skills; }
    public void setSkills(String skills) { this.skills = skills; }

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
}
