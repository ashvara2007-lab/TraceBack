
package com.traceback.traceback.dto;

public class UserProfileResponse {

    private String userId;
    private String name;
    private String email;
    private String phoneNumber;

    public UserProfileResponse(
            String userId,
            String name,
            String email,
            String phoneNumber
    ) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.phoneNumber = phoneNumber;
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
}
