
package com.traceback.traceback.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "itemRequests")
public class ItemRequest {

    @Id
    private String id;

    private String lostReportId;
    private String foundItemId;

    private String claimantId;
    private String claimantName;

    private String finderId;
    private String finderName;

    // Private ownership-identifying information
    private String ownershipDetails;

    private RequestStatus status;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public ItemRequest() {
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

    public String getClaimantId() {
        return claimantId;
    }

    public String getClaimantName() {
        return claimantName;
    }

    public String getFinderId() {
        return finderId;
    }

    public String getFinderName() {
        return finderName;
    }

    public String getOwnershipDetails() {
        return ownershipDetails;
    }

    public RequestStatus getStatus() {
        return status;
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

    public void setClaimantId(String claimantId) {
        this.claimantId = claimantId;
    }

    public void setClaimantName(String claimantName) {
        this.claimantName = claimantName;
    }

    public void setFinderId(String finderId) {
        this.finderId = finderId;
    }

    public void setFinderName(String finderName) {
        this.finderName = finderName;
    }

    public void setOwnershipDetails(String ownershipDetails) {
        this.ownershipDetails = ownershipDetails;
    }

    public void setStatus(RequestStatus status) {
        this.status = status;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
