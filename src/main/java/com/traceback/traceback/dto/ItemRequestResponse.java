
package com.traceback.traceback.dto;

import com.traceback.traceback.model.RequestStatus;

import java.time.LocalDateTime;

public class ItemRequestResponse {

    private String id;
    private String lostReportId;
    private String foundItemId;

    private String claimantId;
    private String claimantName;

    private String finderId;
    private String finderName;

    private String ownershipDetails;

    private RequestStatus status;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public ItemRequestResponse(
            String id,
            String lostReportId,
            String foundItemId,
            String claimantId,
            String claimantName,
            String finderId,
            String finderName,
            String ownershipDetails,
            RequestStatus status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.lostReportId = lostReportId;
        this.foundItemId = foundItemId;
        this.claimantId = claimantId;
        this.claimantName = claimantName;
        this.finderId = finderId;
        this.finderName = finderName;
        this.ownershipDetails = ownershipDetails;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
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
}
