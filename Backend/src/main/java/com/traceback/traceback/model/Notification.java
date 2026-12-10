
package com.traceback.traceback.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "notifications")
public class Notification {

    @Id
    private String id;

    private String recipientId;
    private String title;
    private String message;
    private String type;

    private String relatedRequestId;
    private String relatedLostReportId;
    private String relatedFoundItemId;

    private boolean read;

    private LocalDateTime createdAt;

    public Notification() {
    }

    public String getId() {
        return id;
    }

    public String getRecipientId() {
        return recipientId;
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

    public void setId(String id) {
        this.id = id;
    }

    public void setRecipientId(String recipientId) {
        this.recipientId = recipientId;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public void setType(String type) {
        this.type = type;
    }

    public void setRelatedRequestId(String relatedRequestId) {
        this.relatedRequestId = relatedRequestId;
    }

    public void setRelatedLostReportId(String relatedLostReportId) {
        this.relatedLostReportId = relatedLostReportId;
    }

    public void setRelatedFoundItemId(String relatedFoundItemId) {
        this.relatedFoundItemId = relatedFoundItemId;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
