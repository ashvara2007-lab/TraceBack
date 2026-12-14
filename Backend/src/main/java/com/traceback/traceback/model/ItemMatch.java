package com.traceback.traceback.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "itemMatches")
@CompoundIndex(name = "lost_found_pair_idx", def = "{'lostReportId': 1, 'foundItemId': 1}", unique = true)
public class ItemMatch {

    @Id
    private String id;

    private String lostReportId;
    private String foundItemId;
    private String lostOwnerId;
    private String foundOwnerId;

    private int matchScore;
    private String confidenceLevel;
    private String matchExplanation;

    private boolean notified;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public ItemMatch() {
    }

    public String getId() {
        return id;
    }

    public String getLostReportId() {
        return lostReportId;
    }

    public String getFoundItemId() {
        return foundItemId;
    }

    public String getLostOwnerId() {
        return lostOwnerId;
    }

    public String getFoundOwnerId() {
        return foundOwnerId;
    }

    public int getMatchScore() {
        return matchScore;
    }

    public String getConfidenceLevel() {
        return confidenceLevel;
    }

    public String getMatchExplanation() {
        return matchExplanation;
    }

    public boolean isNotified() {
        return notified;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setId(String id) {
        this.id = id;
    }

    public void setLostReportId(String lostReportId) {
        this.lostReportId = lostReportId;
    }

    public void setFoundItemId(String foundItemId) {
        this.foundItemId = foundItemId;
    }

    public void setLostOwnerId(String lostOwnerId) {
        this.lostOwnerId = lostOwnerId;
    }

    public void setFoundOwnerId(String foundOwnerId) {
        this.foundOwnerId = foundOwnerId;
    }

    public void setMatchScore(int matchScore) {
        this.matchScore = matchScore;
    }

    public void setConfidenceLevel(String confidenceLevel) {
        this.confidenceLevel = confidenceLevel;
    }

    public void setMatchExplanation(String matchExplanation) {
        this.matchExplanation = matchExplanation;
    }

    public void setNotified(boolean notified) {
        this.notified = notified;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
