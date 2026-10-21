package com.homeimprove.backend.model;

/** Log in with a username or an email address, plus the password. */
public class LoginRequest {

    private String login;
    private String password;

    public String getLogin() { return login; }
    public void setLogin(String login) { this.login = login; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
