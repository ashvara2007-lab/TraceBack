
package com.traceback.traceback.service;

import com.traceback.traceback.dto.HandoverScheduleRequest;
import com.traceback.traceback.dto.ItemRequestRequest;
import com.traceback.traceback.dto.ItemRequestResponse;
import com.traceback.traceback.dto.OwnershipVerificationRequest;
import com.traceback.traceback.dto.QrTokenResponse;

import com.traceback.traceback.exception.ReportNotFoundException;

import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.OwnershipVerificationStatus;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;

import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

@Service
public class ItemRequestService {

    private static final String QR_PREFIX = "TRACEBACK_QR:";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ItemRequestRepository itemRequestRepository;
    private final LostReportRepository lostReportRepository;
    private final FoundItemRepository foundItemRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final MatchingService matchingService;
    private final PointsService pointsService;

    @Value("${app.qr.token-ttl-minutes:10}")
    private long qrTokenTtlMinutes;

    public ItemRequestService(
            ItemRequestRepository itemRequestRepository,
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            UserRepository userRepository,
            NotificationService notificationService,
            MatchingService matchingService,
            PointsService pointsService
    ) {
        this.itemRequestRepository = itemRequestRepository;
        this.lostReportRepository = lostReportRepository;
        this.foundItemRepository = foundItemRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.matchingService = matchingService;
        this.pointsService = pointsService;
    }

    // 1. Create a claim request
    public ItemRequestResponse createRequest(
            ItemRequestRequest request,
            String email
    ) {

        User claimant = getUser(email);

        LostReport lostReport = getLostReport(
                request.getLostReportId()
        );

        FoundItem foundItem = getFoundItem(
                request.getFoundItemId()
        );

        if (!Objects.equals(lostReport.getUserId(), claimant.getId())) {
            throw new AccessDeniedException(
                    "You can only request items for your own lost reports"
            );
        }

        if (Objects.equals(foundItem.getUserId(), claimant.getId())) {
            throw new IllegalArgumentException(
                    "You cannot request your own found item"
            );
        }

        if (lostReport.isArchived() || !"OPEN".equals(lostReport.getStatus())) {
            throw new IllegalArgumentException(
                    "This Lost Report is no longer open"
            );
        }

        if (foundItem.isArchived() || !"AVAILABLE".equals(foundItem.getStatus())) {
            throw new IllegalArgumentException(
                    "This Found Item is no longer available"
            );
        }

        if (itemRequestRepository.existsByLostReportIdAndFoundItemId(
                lostReport.getId(),
                foundItem.getId()
        )) {
            throw new IllegalArgumentException(
                    "A request already exists for this Lost Report and Found Item"
            );
        }

        if (request.getOwnershipDetails() == null
                || request.getOwnershipDetails().isBlank()) {
            throw new IllegalArgumentException(
                    "Ownership details are required"
            );
        }

        LocalDateTime now = LocalDateTime.now();

        ItemRequest itemRequest = new ItemRequest();

        itemRequest.setLostReportId(lostReport.getId());
        itemRequest.setFoundItemId(foundItem.getId());

        itemRequest.setClaimantId(claimant.getId());
        itemRequest.setClaimantName(claimant.getName());

        itemRequest.setFinderId(foundItem.getUserId());
        itemRequest.setFinderName(foundItem.getUserName());

        itemRequest.setOwnershipDetails(
                request.getOwnershipDetails().trim()
        );

        itemRequest.setVerificationStatus(
                OwnershipVerificationStatus.PENDING
        );

        itemRequest.setStatus(RequestStatus.PENDING);

        itemRequest.setFinderHandoverConfirmed(false);
        itemRequest.setClaimantReceiptConfirmed(false);

        itemRequest.setCreatedAt(now);
        itemRequest.setUpdatedAt(now);

        ItemRequest saved = itemRequestRepository.save(itemRequest);

        notifyRequestEvent(
                saved.getFinderId(),
                "New Claim Request",
                claimant.getName()
                        + " has submitted a claim request for your found item.",
                "REQUEST_CREATED",
                saved.getId()
        );

        return mapToResponse(saved);
    }

    // 2. View requests sent by claimant
    public List<ItemRequestResponse> getSentRequests(String email) {

        User user = getUser(email);

        return itemRequestRepository
                .findByClaimantId(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // 3. View requests received by finder
    public List<ItemRequestResponse> getReceivedRequests(String email) {

        User user = getUser(email);

        return itemRequestRepository
                .findByFinderId(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // 4. View a specific request
    public ItemRequestResponse getRequestById(
            String requestId,
            String email
    ) {

        User user = getUser(email);
        ItemRequest request = getRequest(requestId);

        verifyParticipant(request, user.getId());

        return mapToResponse(request);
    }

    // 5. Finder verifies ownership details
    public ItemRequestResponse verifyOwnership(
            String requestId,
            OwnershipVerificationRequest verification,
            String email
    ) {

        User finder = getUser(email);
        ItemRequest request = getRequest(requestId);

        verifyFinder(request, finder.getId());
        verifyPending(request);

        if (request.getVerificationStatus()
                != OwnershipVerificationStatus.PENDING) {
            throw new IllegalArgumentException(
                    "Ownership verification has already been completed"
            );
        }

        verifyRequestRelationships(request);

        if (verification.getVerified() == null) {
            throw new IllegalArgumentException(
                    "Verification decision is required"
            );
        }

        LocalDateTime now = LocalDateTime.now();

        boolean verified = verification.getVerified();

        request.setVerificationStatus(
                verified
                        ? OwnershipVerificationStatus.VERIFIED
                        : OwnershipVerificationStatus.FAILED
        );

        String remarks = verification.getRemarks();

        request.setVerificationRemarks(
                remarks == null || remarks.isBlank()
                        ? null
                        : remarks.trim()
        );

        request.setVerifiedBy(finder.getId());
        request.setVerifiedAt(now);
        request.setUpdatedAt(now);

        if (!verified) {
            request.setStatus(RequestStatus.REJECTED);
        }

        ItemRequest saved = itemRequestRepository.save(request);

        if (verified) {
            notificationService.createNotification(
                    request.getClaimantId(),
                    "Ownership Verified",
                    "The finder has verified your ownership details. Your request can now be considered for acceptance.",
                    "OWNERSHIP_VERIFIED",
                    request.getId()
            );
        } else {
            notificationService.createNotification(
                    request.getClaimantId(),
                    "Ownership Verification Failed",
                    "The finder could not verify your ownership details."
                            + formatRemarks(remarks),
                    "OWNERSHIP_VERIFICATION_FAILED",
                    request.getId()
            );
        }

        return mapToResponse(saved);
    }

    // 6. Finder accepts verified request
    public ItemRequestResponse acceptRequest(
            String requestId,
            String email
    ) {

        User finder = getUser(email);
        ItemRequest request = getRequest(requestId);

        verifyFinder(request, finder.getId());
        verifyPending(request);

        if (request.getVerificationStatus()
                != OwnershipVerificationStatus.VERIFIED) {
            throw new IllegalArgumentException(
                    "Ownership must be verified before accepting"
            );
        }

        verifyRequestRelationships(request);

        FoundItem foundItem = getFoundItem(request.getFoundItemId());
        LostReport lostReport = getLostReport(request.getLostReportId());

        LocalDateTime now = LocalDateTime.now();

        request.setStatus(RequestStatus.ACCEPTED);
        request.setAcceptedAt(now);
        request.setUpdatedAt(now);

        foundItem.setStatus("CLAIMED");
        foundItem.setUpdatedAt(now);

        lostReport.setStatus("MATCHED");
        lostReport.setUpdatedAt(now);

        foundItemRepository.save(foundItem);
        lostReportRepository.save(lostReport);
        matchingService.removeMatchesForFoundItem(foundItem.getId());
        matchingService.removeMatchesForLostReport(lostReport.getId());

        List<ItemRequest> otherRequests =
                itemRequestRepository.findByFoundItemIdAndStatus(
                        foundItem.getId(),
                        RequestStatus.PENDING
                );

        for (ItemRequest other : otherRequests) {

            if (!other.getId().equals(request.getId())) {
                other.setStatus(RequestStatus.REJECTED);
                other.setUpdatedAt(now);

                notificationService.createNotification(
                        other.getClaimantId(),
                        "Claim Request Closed",
                        "Another claim request for this found item was accepted.",
                        "REQUEST_AUTO_REJECTED",
                        other.getId()
                );
            }
        }

        itemRequestRepository.saveAll(otherRequests);

        ItemRequest saved = itemRequestRepository.save(request);

        notificationService.createNotification(
                request.getClaimantId(),
                "Claim Request Accepted",
                "The finder has accepted your claim request. You can now coordinate the item handover.",
                "REQUEST_ACCEPTED",
                request.getId()
        );

        return mapToResponse(saved);
    }

    // 7. Finder rejects a request
    public ItemRequestResponse rejectRequest(
            String requestId,
            String email
    ) {

        User finder = getUser(email);
        ItemRequest request = getRequest(requestId);

        verifyFinder(request, finder.getId());
        verifyPending(request);

        request.setStatus(RequestStatus.REJECTED);
        request.setUpdatedAt(LocalDateTime.now());

        ItemRequest saved = itemRequestRepository.save(request);

        notificationService.createNotification(
                request.getClaimantId(),
                "Claim Request Rejected",
                "The finder has rejected your claim request.",
                "REQUEST_REJECTED",
                request.getId()
        );

        return mapToResponse(saved);
    }

    // 8. Finder confirms physical handover
    public ItemRequestResponse confirmHandover(
            String requestId,
            String email
    ) {

        User finder = getUser(email);
        ItemRequest request = getRequest(requestId);

        verifyFinder(request, finder.getId());
        verifyAccepted(request);

        if (request.isFinderHandoverConfirmed()) {
            throw new IllegalArgumentException(
                    "Handover has already been confirmed"
            );
        }

        LocalDateTime now = LocalDateTime.now();

        request.setFinderHandoverConfirmed(true);
        request.setHandoverConfirmedAt(now);
        request.setUpdatedAt(now);

        completeReturnIfBothConfirmed(request, now);

        ItemRequest saved = itemRequestRepository.save(request);

        if (saved.getStatus() == RequestStatus.COMPLETED) {
            awardPointsForCompletedReturn(saved);
            notifyReturnCompleted(saved);
        } else {
            notifyRequestEvent(
                    saved.getClaimantId(),
                    "Item Handover Confirmed",
                    "The finder has confirmed handing over the item. Please confirm receipt once you have received it.",
                    "HANDOVER_CONFIRMED",
                    saved.getId()
            );
        }

        return mapToResponse(saved);
    }

    // 9. Claimant confirms receipt
    public ItemRequestResponse confirmReceipt(
            String requestId,
            String email
    ) {

        User claimant = getUser(email);
        ItemRequest request = getRequest(requestId);

        verifyClaimant(request, claimant.getId());
        verifyAccepted(request);

        if (request.isClaimantReceiptConfirmed()) {
            throw new IllegalArgumentException(
                    "Receipt has already been confirmed"
            );
        }

        LocalDateTime now = LocalDateTime.now();

        request.setClaimantReceiptConfirmed(true);
        request.setReceiptConfirmedAt(now);
        request.setUpdatedAt(now);

        completeReturnIfBothConfirmed(request, now);

        ItemRequest saved = itemRequestRepository.save(request);

        if (saved.getStatus() == RequestStatus.COMPLETED) {
            awardPointsForCompletedReturn(saved);
            notifyReturnCompleted(saved);
        } else {
            notifyRequestEvent(
                    saved.getFinderId(),
                    "Item Receipt Confirmed",
                    "The claimant has confirmed receiving the item. Waiting for your handover confirmation to complete the return.",
                    "RECEIPT_CONFIRMED",
                    saved.getId()
            );
        }

        return mapToResponse(saved);
    }

    // 9a. Schedule or update optional campus handover meetup
    public ItemRequestResponse scheduleHandover(
            String requestId,
            HandoverScheduleRequest scheduleRequest,
            String email
    ) {
        User actor = getUser(email);
        ItemRequest request = getRequest(requestId);

        verifyParticipant(request, actor.getId());
        verifyAccepted(request);

        LocalDateTime now = LocalDateTime.now();
        request.setScheduledLocation(scheduleRequest.getLocation().name());
        request.setScheduledAt(scheduleRequest.getScheduledAt());
        request.setScheduledByUserId(actor.getId());
        request.setScheduledByName(actor.getName());
        request.setScheduledNotes(
                scheduleRequest.getNotes() == null || scheduleRequest.getNotes().isBlank()
                        ? null
                        : scheduleRequest.getNotes().trim()
        );
        request.setUpdatedAt(now);

        ItemRequest saved = itemRequestRepository.save(request);

        String recipientId = Objects.equals(actor.getId(), request.getFinderId())
                ? request.getClaimantId()
                : request.getFinderId();
        String locationLabel = scheduleRequest.getLocation().name().replace('_', ' ');

        notifyRequestEvent(
                recipientId,
                "Handover Appointment Updated",
                actor.getName() + " proposed meeting at " + locationLabel + " on "
                        + scheduleRequest.getScheduledAt().toLocalDate() + " at "
                        + scheduleRequest.getScheduledAt().toLocalTime().withSecond(0).withNano(0) + ".",
                "HANDOVER_SCHEDULED",
                saved.getId()
        );

        return mapToResponse(saved);
    }

    // 9b. Finder generates a single-use, time-limited QR handover token
    public QrTokenResponse generateQrToken(String requestId, String email) {
        User finder = getUser(email);
        ItemRequest request = getRequest(requestId);

        verifyFinder(request, finder.getId());
        verifyAccepted(request);

        byte[] randomBytes = new byte[24];
        SECURE_RANDOM.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        LocalDateTime now = LocalDateTime.now();
        long ttlMinutes = Math.max(1L, qrTokenTtlMinutes);
        LocalDateTime expiresAt = now.plusMinutes(ttlMinutes);

        request.setQrTokenHash(sha256Hex(rawToken));
        request.setQrTokenExpiresAt(expiresAt);
        request.setQrTokenUsed(false);
        request.setQrTokenUsedAt(null);
        request.setUpdatedAt(now);
        itemRequestRepository.save(request);

        String qrPayload = QR_PREFIX + request.getId() + ":" + rawToken;
        return new QrTokenResponse(request.getId(), qrPayload, expiresAt, ttlMinutes * 60L);
    }

    // 9c. Claimant scans the finder's QR code to verify physical handover and complete return
    public ItemRequestResponse verifyQrHandover(
            String expectedRequestId,
            String qrPayload,
            String email
    ) {
        User claimant = getUser(email);

        if (qrPayload == null || !qrPayload.startsWith(QR_PREFIX)) {
            throw new IllegalArgumentException("Invalid QR code");
        }

        String remainder = qrPayload.substring(QR_PREFIX.length());
        int splitIdx = remainder.indexOf(':');
        if (splitIdx <= 0 || splitIdx >= remainder.length() - 1) {
            throw new IllegalArgumentException("Invalid QR code");
        }

        String parsedRequestId = remainder.substring(0, splitIdx).trim();
        String rawToken = remainder.substring(splitIdx + 1).trim();

        if (expectedRequestId != null && !expectedRequestId.isBlank()
                && !Objects.equals(expectedRequestId.trim(), parsedRequestId)) {
            throw new IllegalArgumentException("This QR code does not belong to the selected claim request");
        }

        ItemRequest request = getRequest(parsedRequestId);
        verifyClaimant(request, claimant.getId());

        if (request.getStatus() != RequestStatus.ACCEPTED) {
            throw new IllegalArgumentException("QR handover verification is allowed only for accepted requests");
        }

        if (request.getQrTokenHash() == null || request.getQrTokenHash().isBlank()) {
            throw new IllegalArgumentException("No active QR handover code exists for this request");
        }

        if (request.isQrTokenUsed()) {
            throw new IllegalArgumentException("This QR code has already been used");
        }

        LocalDateTime now = LocalDateTime.now();
        if (request.getQrTokenExpiresAt() == null || now.isAfter(request.getQrTokenExpiresAt())) {
            throw new IllegalArgumentException("QR code has expired. Ask the finder to generate a new one.");
        }

        byte[] expectedBytes = request.getQrTokenHash().getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = sha256Hex(rawToken).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
            throw new IllegalArgumentException("Invalid QR code");
        }

        request.setQrTokenUsed(true);
        request.setQrTokenUsedAt(now);

        if (!request.isFinderHandoverConfirmed()) {
            request.setFinderHandoverConfirmed(true);
            request.setHandoverConfirmedAt(now);
        }
        if (!request.isClaimantReceiptConfirmed()) {
            request.setClaimantReceiptConfirmed(true);
            request.setReceiptConfirmedAt(now);
        }
        request.setUpdatedAt(now);

        completeReturnIfBothConfirmed(request, now);

        ItemRequest saved = itemRequestRepository.save(request);
        if (saved.getStatus() == RequestStatus.COMPLETED) {
            awardPointsForCompletedReturn(saved);
            notifyReturnCompleted(saved);
        }

        return mapToResponse(saved);
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    // 10. Complete return after both confirmations
    private void completeReturnIfBothConfirmed(
            ItemRequest request,
            LocalDateTime now
    ) {

        if (!request.isFinderHandoverConfirmed()
                || !request.isClaimantReceiptConfirmed()) {
            return;
        }

        FoundItem foundItem = getFoundItem(request.getFoundItemId());
        LostReport lostReport = getLostReport(request.getLostReportId());

        if (!"CLAIMED".equals(foundItem.getStatus())
                || !"MATCHED".equals(lostReport.getStatus())) {
            throw new IllegalArgumentException(
                    "The associated records are not in a valid state for closure"
            );
        }

        foundItem.setStatus("RETURNED");
        foundItem.setArchived(true);
        foundItem.setArchivedAt(now);
        foundItem.setUpdatedAt(now);

        lostReport.setStatus("CLOSED");
        lostReport.setArchived(true);
        lostReport.setArchivedAt(now);
        lostReport.setUpdatedAt(now);

        request.setStatus(RequestStatus.COMPLETED);
        request.setCompletedAt(now);
        request.setUpdatedAt(now);

        foundItemRepository.save(foundItem);
        lostReportRepository.save(lostReport);
        matchingService.removeMatchesForFoundItem(foundItem.getId());
        matchingService.removeMatchesForLostReport(lostReport.getId());
    }

    private void awardPointsForCompletedReturn(ItemRequest savedRequest) {
        FoundItem foundItem = foundItemRepository.findById(savedRequest.getFoundItemId()).orElse(null);
        LostReport lostReport = lostReportRepository.findById(savedRequest.getLostReportId()).orElse(null);
        PointsService.LostReportSummary summary = lostReport != null
                ? new PointsService.LostReportSummary(lostReport.getComplaintNumber(), lostReport.getTitle())
                : null;
        pointsService.awardReturnCompleted(savedRequest, foundItem, summary);
    }

    // 11. Notify both participants after return completion
    private void notifyReturnCompleted(ItemRequest request) {

        notifyRequestEvent(
                request.getFinderId(),
                "Item Return Completed",
                "Both participants have confirmed the handover. The Lost and Found process is now complete.",
                "RETURN_COMPLETED",
                request.getId()
        );

        notifyRequestEvent(
                request.getClaimantId(),
                "Item Return Completed",
                "Both participants have confirmed the handover. The Lost and Found process is now complete.",
                "RETURN_COMPLETED",
                request.getId()
        );
    }

    private void notifyRequestEvent(
            String recipientId,
            String title,
            String message,
            String type,
            String relatedRequestId
    ) {
        if (recipientId == null) {
            return;
        }
        User recipient = userRepository.findById(recipientId).orElse(null);
        if (recipient != null && !recipient.isRequestNotificationsEnabled()) {
            return;
        }
        notificationService.createNotification(
                recipientId,
                title,
                message,
                type,
                relatedRequestId
        );
    }

    // Helper: Format optional verification remarks
    private String formatRemarks(String remarks) {

        if (remarks == null || remarks.isBlank()) {
            return "";
        }

        return " Remarks: " + remarks.trim();
    }

    // Helper: Validate associated record ownership and status
    private void verifyRequestRelationships(ItemRequest request) {

        LostReport lostReport = getLostReport(request.getLostReportId());
        FoundItem foundItem = getFoundItem(request.getFoundItemId());

        if (!Objects.equals(
                lostReport.getUserId(),
                request.getClaimantId()
        )) {
            throw new AccessDeniedException(
                    "Claimant does not own the associated Lost Report"
            );
        }

        if (!Objects.equals(
                foundItem.getUserId(),
                request.getFinderId()
        )) {
            throw new AccessDeniedException(
                    "Finder does not own the associated Found Item"
            );
        }

        if (!"OPEN".equals(lostReport.getStatus())
                || !"AVAILABLE".equals(foundItem.getStatus())) {
            throw new IllegalArgumentException(
                    "The Lost Report or Found Item is no longer available"
            );
        }
    }

    private void verifyAccepted(ItemRequest request) {

        if (request.getStatus() != RequestStatus.ACCEPTED) {
            throw new IllegalArgumentException(
                    "Return confirmation is allowed only for accepted requests"
            );
        }
    }

    private void verifyClaimant(
            ItemRequest request,
            String userId
    ) {

        if (!Objects.equals(request.getClaimantId(), userId)) {
            throw new AccessDeniedException(
                    "Only the claimant can confirm receipt"
            );
        }
    }

    private void verifyParticipant(
            ItemRequest request,
            String userId
    ) {

        if (!Objects.equals(request.getClaimantId(), userId)
                && !Objects.equals(request.getFinderId(), userId)) {
            throw new AccessDeniedException(
                    "You are not authorized to view this request"
            );
        }
    }

    private void verifyFinder(
            ItemRequest request,
            String userId
    ) {

        if (!Objects.equals(request.getFinderId(), userId)) {
            throw new AccessDeniedException(
                    "Only the finder can manage this request"
            );
        }
    }

    private void verifyPending(ItemRequest request) {

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new IllegalArgumentException(
                    "Only pending requests can be managed"
            );
        }
    }

    private User getUser(String email) {

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );
    }

    private ItemRequest getRequest(String requestId) {

        return itemRequestRepository.findById(requestId)
                .orElseThrow(() ->
                        new ReportNotFoundException("Request not found")
                );
    }

    private FoundItem getFoundItem(String id) {

        return foundItemRepository.findById(id)
                .orElseThrow(() ->
                        new ReportNotFoundException("Found item not found")
                );
    }

    private LostReport getLostReport(String id) {

        return lostReportRepository.findById(id)
                .orElseThrow(() ->
                        new ReportNotFoundException("Lost report not found")
                );
    }

    private ItemRequestResponse mapToResponse(ItemRequest request) {

        ItemRequestResponse response = new ItemRequestResponse(
                request.getId(),
                request.getLostReportId(),
                request.getFoundItemId(),
                request.getClaimantId(),
                request.getClaimantName(),
                request.getFinderId(),
                request.getFinderName(),
                request.getOwnershipDetails(),
                request.getVerificationStatus(),
                request.getVerificationRemarks(),
                request.getVerifiedBy(),
                request.getVerifiedAt(),
                request.getStatus(),
                request.isFinderHandoverConfirmed(),
                request.isClaimantReceiptConfirmed(),
                request.getHandoverConfirmedAt(),
                request.getReceiptConfirmedAt(),
                request.getCompletedAt(),
                request.getCreatedAt(),
                request.getUpdatedAt()
        );

        lostReportRepository.findById(request.getLostReportId()).ifPresent(lost -> {
            response.setLostComplaintNumber(lost.getComplaintNumber());
            response.setLostReportTitle(lost.getTitle());
            response.setLostReportDescription(lost.getDescription());
        });

        foundItemRepository.findById(request.getFoundItemId()).ifPresent(found -> {
            response.setFoundNumber(found.getFoundNumber());
            response.setFoundItemTitle(found.getTitle());
            response.setFoundItemDescription(found.getDescription());
            response.setFoundItemCategory(found.getCategory());
            response.setFoundItemLocation(found.getLocation());
            response.setFoundItemImageId(found.getImageId());
        });

        response.setAcceptedAt(request.getAcceptedAt());
        response.setScheduledLocation(request.getScheduledLocation());
        response.setScheduledAt(request.getScheduledAt());
        response.setScheduledByName(request.getScheduledByName());
        response.setScheduledNotes(request.getScheduledNotes());
        boolean hasActiveQr = request.getQrTokenHash() != null
                && !request.getQrTokenHash().isBlank()
                && !request.isQrTokenUsed()
                && request.getQrTokenExpiresAt() != null
                && LocalDateTime.now().isBefore(request.getQrTokenExpiresAt());
        response.setQrActive(hasActiveQr);
        response.setQrTokenExpiresAt(hasActiveQr ? request.getQrTokenExpiresAt() : null);

        return response;
    }
}
