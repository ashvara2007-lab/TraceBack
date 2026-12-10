package com.traceback.traceback.dto;

public class AuthResponse {

    private String token;
    private String userId;
    private String name;
    private String email;
    private String phoneNumber;
    private String avatarImageId;
    private int totalPoints;

    public AuthResponse(String token, String userId, String name, String email) {
        this(token, userId, name, email, null, null, 0);
    }

    public AuthResponse(String token, String userId, String name, String email, String phoneNumber) {
        this(token, userId, name, email, phoneNumber, null, 0);
    }

    public AuthResponse(
            String token,
            String userId,
            String name,
            String email,
            String phoneNumber,
            String avatarImageId,
            int totalPoints
    ) {
        this.token = token;
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.avatarImageId = avatarImageId;
        this.totalPoints = totalPoints;
    }

    public String getToken() {
        return token;
    }

    public String getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getAvatarImageId() {
        return avatarImageId;
    }

    public int getTotalPoints() {
        return totalPoints;
    }
}