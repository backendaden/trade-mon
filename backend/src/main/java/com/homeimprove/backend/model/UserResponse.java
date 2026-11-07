package com.homeimprove.backend.model;

import com.homeimprove.backend.service.SkillMatcher;

import java.util.List;

/**
 * The signed-in user's own account, returned after signup and login.
 * Never carries the password. Contact details are included because this goes
 * only to the person who just proved they own the account.
 */
public class UserResponse {

    private Long id;
    private String username;
    private String role;
    private String fullName;
    private String email;
    private String phone;
    private String trade;
    private String serviceArea;
    private Integer experienceYears;
    private String licenseNumber;
    private String insuranceCompany;
    private String insurancePolicy;
    private String businessRegistration;
    private List<String> skills;
    private String bio;
    private List<Long> workPhotoIds;

    public static UserResponse from(User user, List<Long> workPhotoIds) {
        UserResponse response = new UserResponse();
        response.id = user.getId();
        response.username = user.getUsername();
        response.role = user.getRole();
        response.fullName = user.getFullName();
        response.email = user.getEmail();
        response.phone = user.getPhone();
        response.trade = user.getTrade();
        response.serviceArea = user.getServiceArea();
        response.experienceYears = user.getExperienceYears();
        response.licenseNumber = user.getLicenseNumber();
        response.insuranceCompany = user.getInsuranceCompany();
        response.insurancePolicy = user.getInsurancePolicy();
        response.businessRegistration = user.getBusinessRegistration();
        response.skills = SkillMatcher.splitSkills(user.getSkills());
        response.bio = user.getBio();
        response.workPhotoIds = workPhotoIds;
        return response;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getRole() { return role; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getTrade() { return trade; }
    public String getServiceArea() { return serviceArea; }
    public Integer getExperienceYears() { return experienceYears; }
    public String getLicenseNumber() { return licenseNumber; }
    public String getInsuranceCompany() { return insuranceCompany; }
    public String getInsurancePolicy() { return insurancePolicy; }
    public String getBusinessRegistration() { return businessRegistration; }
    public List<String> getSkills() { return skills; }
    public String getBio() { return bio; }
    public List<Long> getWorkPhotoIds() { return workPhotoIds; }
}
