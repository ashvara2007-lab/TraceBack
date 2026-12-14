package com.traceback.traceback.dto;

import com.traceback.traceback.model.ItemCategory;

import java.time.LocalDateTime;

public class MatchingResponse {

    private String matchId;
    private String lostReportId;
    private String lostComplaintNumber;
    private String lostReportTitle;

    private String foundItemId;
    private String foundNumber;
    private String title;
    private String description;
    private String brand;
    private String distinguishingFeatures;
    private ItemCategory category;
    private String location;
    private LocalDateTime foundDate;
    private String imageId;

    private int matchScore;
    private String confidenceLevel;
    private String matchExplanation;
    private boolean alreadyRequested;

    public MatchingResponse(
            String foundItemId,
            String foundNumber,
            String title,
            String description,
            ItemCategory category,
            String location,
            LocalDateTime foundDate
    ) {
        this(null, null, null, null, foundItemId, foundNumber, title, description, category, location, foundDate, null, 0, null, false);
    }

    public MatchingResponse(
            String matchId,
            String lostReportId,
            String lostComplaintNumber,
            String lostReportTitle,
            String foundItemId,
            String foundNumber,
            String title,
            String description,
            ItemCategory category,
            String location,
            LocalDateTime foundDate,
            String imageId,
            int matchScore,
            String matchExplanation,
            boolean alreadyRequested
    ) {
        this.matchId = matchId;
        this.lostReportId = lostReportId;
        this.lostComplaintNumber = lostComplaintNumber;
        this.lostReportTitle = lostReportTitle;
        this.foundItemId = foundItemId;
        this.foundNumber = foundNumber;
        this.title = title;
        this.description = description;
        this.category = category;
        this.location = location;
        this.foundDate = foundDate;
        this.imageId = imageId;
        this.matchScore = matchScore;
        this.matchExplanation = matchExplanation;
        this.alreadyRequested = alreadyRequested;
    }

    public String getMatchId() {
        return matchId;
    }

    public String getLostReportId() {
        return lostReportId;
    }

    public String getLostComplaintNumber() {
        return lostComplaintNumber;
    }

    public String getLostReportTitle() {
        return lostReportTitle;
    }

    public String getFoundItemId() {
        return foundItemId;
    }

    public String getFoundNumber() {
        return foundNumber;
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

    public LocalDateTime getFoundDate() {
        return foundDate;
    }

    public String getImageId() {
        return imageId;
    }

    public int getMatchScore() {
        return matchScore;
    }

    public String getConfidenceLevel() {
        return confidenceLevel;
    }

    public void setConfidenceLevel(String confidenceLevel) {
        this.confidenceLevel = confidenceLevel;
    }

    public String getMatchExplanation() {
        return matchExplanation;
    }

    public boolean isAlreadyRequested() {
        return alreadyRequested;
    }
}
