
package com.traceback.traceback.dto;

public class ContactDetailsResponse {

    private String userId;
    private String name;
    private String phoneNumber;

    public ContactDetailsResponse(
            String userId,
            String name,
            String phoneNumber
    ) {
        this.userId = userId;
        this.name = name;
        this.phoneNumber = phoneNumber;
    }

    public String getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }
}
