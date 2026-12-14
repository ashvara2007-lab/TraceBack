package com.traceback.traceback.dto;

import com.traceback.traceback.model.ItemCategory;

import java.time.LocalDateTime;

public class LostReportResponse {

    private String id;
    private String complaintNumber;
    private String title;
    private String description;
    private String brand;
    private String distinguishingFeatures;
    private ItemCategory category;
    private String location;
    private LocalDateTime lostDate;
    private String imageId;
    private String userId;
    private String userName;
    private String status;
    private LocalDateTime createdAt;

    public LostReportResponse(
            String id,
            String complaintNumber,
            String title,
            String description,
            ItemCategory category,
            String location,
            LocalDateTime lostDate,
            String imageId,
            String userId,
            String userName,
            String status,
            LocalDateTime createdAt
    ) {
        this.id = id;
        this.complaintNumber = complaintNumber;
        this.title = title;
        this.description = description;
        this.category = category;
        this.location = location;
        this.lostDate = lostDate;
        this.imageId = imageId;
        this.userId = userId;
        this.userName = userName;
        this.status = status;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getComplaintNumber() {
        return complaintNumber;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getBrand() {
        return brand;
    }

    public String getDistinguishingFeatures() {
        return distinguishingFeatures;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public void setDistinguishingFeatures(String distinguishingFeatures) {
        this.distinguishingFeatures = distinguishingFeatures;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public String getLocation() {
        return location;
    }

    public LocalDateTime getLostDate() {
        return lostDate;
    }

    public String getImageId() {
        return imageId;
    }

    public String getUserId() {
        return userId;
    }

    public String getUserName() {
        return userName;
    }

    public String getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}