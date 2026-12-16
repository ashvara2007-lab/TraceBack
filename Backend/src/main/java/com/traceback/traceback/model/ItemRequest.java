
package com.traceback.traceback.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "itemRequests")
@CompoundIndex(
        name = "unique_lost_found_request",
        def = "{'lostReportId': 1, 'foundItemId': 1}",
        unique = true
)
public class ItemRequest {

    @Id
    private String id;

    private String lostReportId;
    private String foundItemId;

    private String claimantId;
    private String claimantName;

    private String finderId;
    private String finderName;

    private String ownershipDetails;

    // Ownership verification
    private OwnershipVerificationStatus verificationStatus;
    private String verificationRemarks;
    private String verifiedBy;
    private LocalDateTime verifiedAt;

    private RequestStatus status;

    // Return confirmation
    private boolean finderHandoverConfirmed;
    private boolean claimantReceiptConfirmed;

    // QR handover token (single-use, time-limited, stored as SHA-256 hash)
    private String qrTokenHash;
    private LocalDateTime qrTokenExpiresAt;
    private boolean qrTokenUsed;
    private LocalDateTime qrTokenUsedAt;

    // Handover appointment coordination
    private String scheduledLocation;
    private LocalDateTime scheduledAt;
    private String scheduledByUserId;
    private String scheduledByName;
    private String scheduledNotes;
    private LocalDateTime acceptedAt;

    private LocalDateTime handoverConfirmedAt;
    private LocalDateTime receiptConfirmedAt;
    private LocalDateTime completedAt;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @Version
    private Long version;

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

    public String getQrTokenHash() {
        return qrTokenHash;
    }

    public LocalDateTime getQrTokenExpiresAt() {
        return qrTokenExpiresAt;
    }

    public boolean isQrTokenUsed() {
        return qrTokenUsed;
    }

    public LocalDateTime getQrTokenUsedAt() {
        return qrTokenUsedAt;
    }

    public String getScheduledLocation() {
        return scheduledLocation;
    }

    public LocalDateTime getScheduledAt() {
        return scheduledAt;
    }

    public String getScheduledByUserId() {
        return scheduledByUserId;
    }

    public String getScheduledByName() {
        return scheduledByName;
    }

    public String getScheduledNotes() {
        return scheduledNotes;
    }

    public LocalDateTime getAcceptedAt() {
        return acceptedAt;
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

    public void setVerificationStatus(
            OwnershipVerificationStatus verificationStatus
    ) {
        this.verificationStatus = verificationStatus;
    }

    public void setVerificationRemarks(String verificationRemarks) {
        this.verificationRemarks = verificationRemarks;
    }

    public void setVerifiedBy(String verifiedBy) {
        this.verifiedBy = verifiedBy;
    }

    public void setVerifiedAt(LocalDateTime verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public void setStatus(RequestStatus status) {
        this.status = status;
    }

    public void setFinderHandoverConfirmed(
            boolean finderHandoverConfirmed
    ) {
        this.finderHandoverConfirmed = finderHandoverConfirmed;
    }

    public void setClaimantReceiptConfirmed(
            boolean claimantReceiptConfirmed
    ) {
        this.claimantReceiptConfirmed = claimantReceiptConfirmed;
    }

    public void setQrTokenHash(String qrTokenHash) {
        this.qrTokenHash = qrTokenHash;
    }

    public void setQrTokenExpiresAt(LocalDateTime qrTokenExpiresAt) {
        this.qrTokenExpiresAt = qrTokenExpiresAt;
    }

    public void setQrTokenUsed(boolean qrTokenUsed) {
        this.qrTokenUsed = qrTokenUsed;
    }

    public void setQrTokenUsedAt(LocalDateTime qrTokenUsedAt) {
        this.qrTokenUsedAt = qrTokenUsedAt;
    }

    public void setHandoverConfirmedAt(
            LocalDateTime handoverConfirmedAt
    ) {
        this.handoverConfirmedAt = handoverConfirmedAt;
    }

    public void setReceiptConfirmedAt(
            LocalDateTime receiptConfirmedAt
    ) {
        this.receiptConfirmedAt = receiptConfirmedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public void setScheduledLocation(String scheduledLocation) {
        this.scheduledLocation = scheduledLocation;
    }

    public void setScheduledAt(LocalDateTime scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public void setScheduledByUserId(String scheduledByUserId) {
        this.scheduledByUserId = scheduledByUserId;
    }

    public void setScheduledByName(String scheduledByName) {
        this.scheduledByName = scheduledByName;
    }

    public void setScheduledNotes(String scheduledNotes) {
        this.scheduledNotes = scheduledNotes;
    }

    public void setAcceptedAt(LocalDateTime acceptedAt) {
        this.acceptedAt = acceptedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
