package com.traceback.traceback.dto;

import java.time.LocalDateTime;
import java.util.List;

public class UserProfileResponse {

    private String userId;
    private String name;
    private String email;
    private String phoneNumber;
    private String department;
    private String academicYear;
    private String studentId;
    private String avatarImageId;
    private int totalPoints;
    private boolean matchNotificationsEnabled;
    private boolean requestNotificationsEnabled;
    private LocalDateTime createdAt;
    private List<String> departmentOptions;
    private List<String> academicYearOptions;
    private String authProvider = "LOCAL";
    private boolean hasPassword = true;

    public UserProfileResponse(
            String userId,
            String name,
            String email,
            String phoneNumber
    ) {
        this(userId, name, email, phoneNumber, null);
    }

    public UserProfileResponse(
            String userId,
            String name,
            String email,
            String phoneNumber,
            LocalDateTime createdAt
    ) {
        this(userId, name, email, phoneNumber, null, null, null, null, 0, true, true, createdAt, List.of(), List.of());
    }

    public UserProfileResponse(
            String userId,
            String name,
            String email,
            String phoneNumber,
            String department,
            String academicYear,
            String studentId,
            String avatarImageId,
            int totalPoints,
            boolean matchNotificationsEnabled,
            boolean requestNotificationsEnabled,
            LocalDateTime createdAt,
            List<String> departmentOptions,
            List<String> academicYearOptions
    ) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.department = department;
        this.academicYear = academicYear;
        this.studentId = studentId;
        this.avatarImageId = avatarImageId;
        this.totalPoints = totalPoints;
        this.matchNotificationsEnabled = matchNotificationsEnabled;
        this.requestNotificationsEnabled = requestNotificationsEnabled;
        this.createdAt = createdAt;
        this.departmentOptions = departmentOptions;
        this.academicYearOptions = academicYearOptions;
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

    public String getDepartment() {
        return department;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public String getStudentId() {
        return studentId;
    }

    public String getAvatarImageId() {
        return avatarImageId;
    }

    public int getTotalPoints() {
        return totalPoints;
    }

    public boolean isMatchNotificationsEnabled() {
        return matchNotificationsEnabled;
    }

    public boolean isRequestNotificationsEnabled() {
        return requestNotificationsEnabled;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getAuthProvider() {
        return authProvider;
    }

    public void setAuthProvider(String authProvider) {
        this.authProvider = authProvider;
    }

    public boolean isHasPassword() {
        return hasPassword;
    }

    public void setHasPassword(boolean hasPassword) {
        this.hasPassword = hasPassword;
    }

    public List<String> getDepartmentOptions() {
        return departmentOptions;
    }

    public List<String> getAcademicYearOptions() {
        return academicYearOptions;
    }
}
