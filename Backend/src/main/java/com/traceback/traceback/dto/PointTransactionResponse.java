package com.traceback.traceback.dto;

import java.time.LocalDateTime;

public class PointTransactionResponse {

    private String id;
    private int points;
    private String actionType;
    private String referenceId;
    private String description;
    private LocalDateTime createdAt;

    public PointTransactionResponse(
            String id,
            int points,
            String actionType,
            String referenceId,
            String description,
            LocalDateTime createdAt
    ) {
        this.id = id;
        this.points = points;
        this.actionType = actionType;
        this.referenceId = referenceId;
        this.description = description;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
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

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
