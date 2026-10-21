package com.homeimprove.backend.model;

/**
 * Public view of an account for GET /api/users: no password, no email,
 * no phone, no credential numbers.
 */
public class UserSummary {

    private Long id;
    private String username;
    private String role;
    private String trade;

    public static UserSummary from(User user) {
        UserSummary summary = new UserSummary();
        summary.id = user.getId();
        summary.username = user.getUsername();
        summary.role = user.getRole();
        summary.trade = user.getTrade();
        return summary;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getRole() { return role; }
    public String getTrade() { return trade; }
}
