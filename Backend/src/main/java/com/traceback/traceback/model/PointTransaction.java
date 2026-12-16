package com.traceback.traceback.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "pointTransactions")
@CompoundIndex(
        name = "unique_user_action_ref",
        def = "{'userId': 1, 'actionType': 1, 'referenceId': 1}",
        unique = true
)
public class PointTransaction {

    @Id
    private String id;

    private String userId;
    private int points;
    private String actionType;
    private String referenceId;
    private String description;
    private Boolean balanceApplied;
    private LocalDateTime createdAt;

    public PointTransaction() {
    }

    public String getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public int getPoints() {
        return points;
    }

    public String getActionType() {
        return actionType;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public String getDescription() {
        return description;
    }

    public Boolean getBalanceApplied() {
        return balanceApplied;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setId(String id) {
        this.id = id;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public void setPoints(int points) {
        this.points = points;
    }

    public void setActionType(String actionType) {
        this.actionType = actionType;
    }

    public void setReferenceId(String referenceId) {
        this.referenceId = referenceId;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setBalanceApplied(Boolean balanceApplied) {
        this.balanceApplied = balanceApplied;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
