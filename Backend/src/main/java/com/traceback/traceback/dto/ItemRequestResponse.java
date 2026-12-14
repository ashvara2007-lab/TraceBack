
package com.traceback.traceback.dto;

import com.traceback.traceback.model.ItemCategory;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.OwnershipVerificationStatus;

import java.time.LocalDateTime;

public class ItemRequestResponse {

    private String id;
    private String lostReportId;
    private String foundItemId;

    private String lostComplaintNumber;
    private String lostReportTitle;
    private String lostReportDescription;

    private String foundNumber;
    private String foundItemTitle;
    private String foundItemDescription;
    private ItemCategory foundItemCategory;
    private String foundItemLocation;
    private String foundItemImageId;

    private String claimantId;
    private String claimantName;

    private String finderId;
    private String finderName;

    private String ownershipDetails;

    private OwnershipVerificationStatus verificationStatus;
    private String verificationRemarks;
    private String verifiedBy;
    private LocalDateTime verifiedAt;

    private RequestStatus status;

    private boolean finderHandoverConfirmed;
    private boolean claimantReceiptConfirmed;

    private LocalDateTime acceptedAt;
    private String scheduledLocation;
    private LocalDateTime scheduledAt;
    private String scheduledByName;
    private String scheduledNotes;
    private boolean qrActive;
    private LocalDateTime qrTokenExpiresAt;

    private LocalDateTime handoverConfirmedAt;
    private LocalDateTime receiptConfirmedAt;
    private LocalDateTime completedAt;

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
            OwnershipVerificationStatus verificationStatus,
            String verificationRemarks,
            String verifiedBy,
            LocalDateTime verifiedAt,
            RequestStatus status,
            boolean finderHandoverConfirmed,
            boolean claimantReceiptConfirmed,
            LocalDateTime handoverConfirmedAt,
            LocalDateTime receiptConfirmedAt,
            LocalDateTime completedAt,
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
        this.verificationStatus = verificationStatus;
        this.verificationRemarks = verificationRemarks;
        this.verifiedBy = verifiedBy;
        this.verifiedAt = verifiedAt;
        this.status = status;
        this.finderHandoverConfirmed = finderHandoverConfirmed;
        this.claimantReceiptConfirmed = claimantReceiptConfirmed;
        this.handoverConfirmedAt = handoverConfirmedAt;
        this.receiptConfirmedAt = receiptConfirmedAt;
        this.completedAt = completedAt;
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

    public OwnershipVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public String getVerificationRemarks() {
        return verificationRemarks;
    }

    public String getVerifiedBy() {
        return verifiedBy;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public boolean isFinderHandoverConfirmed() {
        return finderHandoverConfirmed;
    }

    public boolean isClaimantReceiptConfirmed() {
        return claimantReceiptConfirmed;
    }

    public LocalDateTime getHandoverConfirmedAt() {
        return handoverConfirmedAt;
    }

    public LocalDateTime getReceiptConfirmedAt() {
        return receiptConfirmedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public String getLostComplaintNumber() {
        return lostComplaintNumber;
    }

    public void setLostComplaintNumber(String lostComplaintNumber) {
        this.lostComplaintNumber = lostComplaintNumber;
    }

    public String getLostReportTitle() {
        return lostReportTitle;
    }

    public void setLostReportTitle(String lostReportTitle) {
        this.lostReportTitle = lostReportTitle;
    }

    public String getLostReportDescription() {
        return lostReportDescription;
    }

    public void setLostReportDescription(String lostReportDescription) {
        this.lostReportDescription = lostReportDescription;
    }

    public String getFoundNumber() {
        return foundNumber;
    }

    public void setFoundNumber(String foundNumber) {
        this.foundNumber = foundNumber;
    }

    public String getFoundItemTitle() {
        return foundItemTitle;
    }

    public void setFoundItemTitle(String foundItemTitle) {
        this.foundItemTitle = foundItemTitle;
    }

    public String getFoundItemDescription() {
        return foundItemDescription;
    }

    public void setFoundItemDescription(String foundItemDescription) {
        this.foundItemDescription = foundItemDescription;
    }

    public ItemCategory getFoundItemCategory() {
        return foundItemCategory;
    }

    public void setFoundItemCategory(ItemCategory foundItemCategory) {
        this.foundItemCategory = foundItemCategory;
    }

    public String getFoundItemLocation() {
        return foundItemLocation;
    }

    public void setFoundItemLocation(String foundItemLocation) {
        this.foundItemLocation = foundItemLocation;
    }

    public String getFoundItemImageId() {
        return foundItemImageId;
    }

    public void setFoundItemImageId(String foundItemImageId) {
        this.foundItemImageId = foundItemImageId;
    }

    public LocalDateTime getAcceptedAt() {
        return acceptedAt;
    }

    public void setAcceptedAt(LocalDateTime acceptedAt) {
        this.acceptedAt = acceptedAt;
    }

    public String getScheduledLocation() {
        return scheduledLocation;
    }

    public void setScheduledLocation(String scheduledLocation) {
        this.scheduledLocation = scheduledLocation;
    }

    public LocalDateTime getScheduledAt() {
        return scheduledAt;
    }

    public void setScheduledAt(LocalDateTime scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public String getScheduledByName() {
        return scheduledByName;
    }

    public void setScheduledByName(String scheduledByName) {
        this.scheduledByName = scheduledByName;
    }

    public String getScheduledNotes() {
        return scheduledNotes;
    }

    public void setScheduledNotes(String scheduledNotes) {
        this.scheduledNotes = scheduledNotes;
    }

    public boolean isQrActive() {
        return qrActive;
    }

    public void setQrActive(boolean qrActive) {
        this.qrActive = qrActive;
    }

    public LocalDateTime getQrTokenExpiresAt() {
        return qrTokenExpiresAt;
    }

    public void setQrTokenExpiresAt(LocalDateTime qrTokenExpiresAt) {
        this.qrTokenExpiresAt = qrTokenExpiresAt;
    }
}
