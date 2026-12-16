
package com.traceback.traceback.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "users")
public class User {

    @Id
    private String id;

    private String name;
    @Indexed(unique = true)
    private String email;
    private String password;
    private String authProvider;
    private String googleSubject;
    private boolean emailVerified;

    // Private contact information
    private String phoneNumber;

    // Campus profile details
    private String department;
    private String academicYear;
    private String studentId;
    private String avatarImageId;

    // Contribution points
    private int totalPoints;

    // Notification preferences
    private boolean matchNotificationsEnabled = true;
    private boolean requestNotificationsEnabled = true;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private long tokenVersion;

    public User() {
    }

    public User(String name, String email, String password) {
        this.name = name;
        this.email = email;
        this.password = password;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }

    public String getAuthProvider() {
        return authProvider;
    }

    public String getGoogleSubject() {
        return googleSubject;
    }

    public boolean isEmailVerified() {
        return emailVerified;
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

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public long getTokenVersion() {
        return tokenVersion;
    }

    public void setId(String id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public void setAuthProvider(String authProvider) {
        this.authProvider = authProvider;
    }

    public void setGoogleSubject(String googleSubject) {
        this.googleSubject = googleSubject;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public void setAcademicYear(String academicYear) {
        this.academicYear = academicYear;
    }

    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    public void setAvatarImageId(String avatarImageId) {
        this.avatarImageId = avatarImageId;
    }

    public void setTotalPoints(int totalPoints) {
        this.totalPoints = totalPoints;
    }

    public void setMatchNotificationsEnabled(boolean matchNotificationsEnabled) {
        this.matchNotificationsEnabled = matchNotificationsEnabled;
    }

    public void setRequestNotificationsEnabled(boolean requestNotificationsEnabled) {
        this.requestNotificationsEnabled = requestNotificationsEnabled;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public void setTokenVersion(long tokenVersion) {
        this.tokenVersion = tokenVersion;
    }
}
