
package com.traceback.traceback.dto;

import java.time.LocalDateTime;

public class NotificationResponse {

    private String id;
    private String title;
    private String message;
    private String type;
    private String relatedRequestId;
    private String relatedLostReportId;
    private String relatedFoundItemId;
    private boolean read;
    private LocalDateTime createdAt;

    public NotificationResponse(
            String id,
            String title,
            String message,
            String type,
            String relatedRequestId,
            boolean read,
            LocalDateTime createdAt
    ) {
        this(id, title, message, type, relatedRequestId, null, null, read, createdAt);
    }

    public NotificationResponse(
            String id,
            String title,
            String message,
            String type,
            String relatedRequestId,
            String relatedLostReportId,
            String relatedFoundItemId,
            boolean read,
            LocalDateTime createdAt
    ) {
        this.id = id;
        this.title = title;
        this.message = message;
        this.type = type;
        this.relatedRequestId = relatedRequestId;
        this.relatedLostReportId = relatedLostReportId;
        this.relatedFoundItemId = relatedFoundItemId;
        this.read = read;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public String getType() {
        return type;
    }

    public String getRelatedRequestId() {
        return relatedRequestId;
    }

    public String getRelatedLostReportId() {
        return relatedLostReportId;
    }

    public String getRelatedFoundItemId() {
        return relatedFoundItemId;
    }

    public boolean isRead() {
        return read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
