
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

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
    private final MongoTemplate mongoTemplate;
    private final NotificationService notificationService;
    private final MatchingService matchingService;
    private final PointsService pointsService;
    private final PlatformTransactionManager transactionManager;

    @Value("${app.qr.token-ttl-minutes:10}")
    private long qrTokenTtlMinutes;

    public ItemRequestService(
            ItemRequestRepository itemRequestRepository,
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            UserRepository userRepository,
            MongoTemplate mongoTemplate,
            NotificationService notificationService,
            MatchingService matchingService,
            PointsService pointsService
    ) {
        this(
                itemRequestRepository,
                lostReportRepository,
                foundItemRepository,
                userRepository,
                mongoTemplate,
                notificationService,
                matchingService,
                pointsService,
                (PlatformTransactionManager) null
        );
    }

    @Autowired
    public ItemRequestService(
            ItemRequestRepository itemRequestRepository,
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            UserRepository userRepository,
            MongoTemplate mongoTemplate,
            NotificationService notificationService,
            MatchingService matchingService,
            PointsService pointsService,
            ObjectProvider<PlatformTransactionManager> transactionManagerProvider
    ) {
        this(
                itemRequestRepository,
                lostReportRepository,
                foundItemRepository,
                userRepository,
                mongoTemplate,
                notificationService,
                matchingService,
                pointsService,
                transactionManagerProvider != null ? transactionManagerProvider.getIfAvailable() : null
        );
    }

    public ItemRequestService(
            ItemRequestRepository itemRequestRepository,
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            UserRepository userRepository,
            MongoTemplate mongoTemplate,
            NotificationService notificationService,
            MatchingService matchingService,
            PointsService pointsService,
            PlatformTransactionManager transactionManager
    ) {
        this.itemRequestRepository = itemRequestRepository;
        this.lostReportRepository = lostReportRepository;
        this.foundItemRepository = foundItemRepository;
        this.userRepository = userRepository;
        this.mongoTemplate = mongoTemplate;
        this.notificationService = notificationService;
        this.matchingService = matchingService;
        this.pointsService = pointsService;
        this.transactionManager = transactionManager;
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

        ItemRequest saved;
        try {
            saved = itemRequestRepository.save(itemRequest);
        } catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException(
                    "A request already exists for this Lost Report and Found Item"
            );
        }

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
        OwnershipVerificationStatus nextVerification =
                verified ? OwnershipVerificationStatus.VERIFIED : OwnershipVerificationStatus.FAILED;
        String cleanRemarks = (verification.getRemarks() == null || verification.getRemarks().isBlank())
                ? null
                : verification.getRemarks().trim();

        Update update = new Update()
                .set("verificationStatus", nextVerification)
                .set("verificationRemarks", cleanRemarks)
                .set("verifiedBy", finder.getId())
                .set("verifiedAt", now)
                .set("updatedAt", now);
        if (!verified) {
            update.set("status", RequestStatus.REJECTED);
        }

        ItemRequest saved = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(request.getId())
                        .and("finderId").is(finder.getId())
                        .and("status").is(RequestStatus.PENDING)
                        .and("verificationStatus").is(OwnershipVerificationStatus.PENDING)),
                update,
                FindAndModifyOptions.options().returnNew(true),
                ItemRequest.class
        );
        if (saved == null) {
            throw new IllegalArgumentException("Ownership verification has already been completed");
        }

        if (verified) {
            notifyRequestEvent(
                    saved.getClaimantId(),
                    "Ownership Verified",
                    "The finder has verified your ownership details. Your request can now be considered for acceptance.",
                    "OWNERSHIP_VERIFIED",
                    saved.getId()
            );
        } else {
            notifyRequestEvent(
                    saved.getClaimantId(),
                    "Ownership Verification Failed",
                    "The finder could not verify your ownership details."
                            + formatRemarks(cleanRemarks),
                    "OWNERSHIP_VERIFICATION_FAILED",
                    saved.getId()
            );
        }

        return mapToResponse(saved);
    }

    // 6. Finder accepts verified request (atomic lock on request, found item, and lost report)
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

        LocalDateTime now = LocalDateTime.now();

        AcceptOutcome outcome = executeWithTransactionFallback(() -> acceptRequestAtomically(request, finder.getId(), now));
        ItemRequest saved = outcome.acceptedRequest();

        matchingService.removeMatchesForFoundItem(outcome.foundItemId());
        matchingService.removeMatchesForLostReport(outcome.lostReportId());

        for (ItemRequest other : outcome.autoRejectedCandidates()) {
            if (!other.getId().equals(saved.getId())) {
                notifyRequestEvent(
                        other.getClaimantId(),
                        "Claim Request Closed",
                        "Another claim request for this found item was accepted.",
                        "REQUEST_AUTO_REJECTED",
                        other.getId()
                );
            }
        }

        notifyRequestEvent(
                saved.getClaimantId(),
                "Claim Request Accepted",
                "The finder has accepted your claim request. You can now coordinate the item handover.",
                "REQUEST_ACCEPTED",
                saved.getId()
        );

        return mapToResponse(saved);
    }

    private AcceptOutcome acceptRequestAtomically(ItemRequest request, String finderId, LocalDateTime now) {
        // Claim FoundItem FIRST so concurrent competing claims fail before mutating ItemRequest
        FoundItem claimedFound = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(request.getFoundItemId())
                        .and("status").is("AVAILABLE")
                        .and("archived").ne(true)),
                new Update()
                        .set("status", "CLAIMED")
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                FoundItem.class
        );
        if (claimedFound == null) {
            throw new IllegalArgumentException("The Found Item is no longer available");
        }

        LostReport matchedLost = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(request.getLostReportId())
                        .and("status").is("OPEN")
                        .and("archived").ne(true)),
                new Update()
                        .set("status", "MATCHED")
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                LostReport.class
        );
        if (matchedLost == null) {
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(claimedFound.getId()).and("status").is("CLAIMED")),
                    new Update().set("status", "AVAILABLE").set("updatedAt", now),
                    FoundItem.class
            );
            throw new IllegalArgumentException("The Lost Report is no longer open");
        }

        ItemRequest saved = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(request.getId())
                        .and("finderId").is(finderId)
                        .and("status").is(RequestStatus.PENDING)
                        .and("verificationStatus").is(OwnershipVerificationStatus.VERIFIED)),
                new Update()
                        .set("status", RequestStatus.ACCEPTED)
                        .set("acceptedAt", now)
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                ItemRequest.class
        );
        if (saved == null) {
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(matchedLost.getId()).and("status").is("MATCHED")),
                    new Update().set("status", "OPEN").set("updatedAt", now),
                    LostReport.class
            );
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(claimedFound.getId()).and("status").is("CLAIMED")),
                    new Update().set("status", "AVAILABLE").set("updatedAt", now),
                    FoundItem.class
            );
            throw new IllegalArgumentException("Request is no longer pending acceptance");
        }

        List<ItemRequest> otherRequests =
                itemRequestRepository.findByFoundItemIdAndStatus(
                        claimedFound.getId(),
                        RequestStatus.PENDING
                );

        mongoTemplate.updateMulti(
                Query.query(Criteria.where("foundItemId").is(claimedFound.getId())
                        .and("_id").ne(saved.getId())
                        .and("status").is(RequestStatus.PENDING)),
                new Update()
                        .set("status", RequestStatus.REJECTED)
                        .set("updatedAt", now),
                ItemRequest.class
        );

        return new AcceptOutcome(saved, claimedFound.getId(), matchedLost.getId(), otherRequests);
    }

    private record AcceptOutcome(
            ItemRequest acceptedRequest,
            String foundItemId,
            String lostReportId,
            List<ItemRequest> autoRejectedCandidates
    ) {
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

        LocalDateTime now = LocalDateTime.now();
        ItemRequest saved = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(request.getId())
                        .and("finderId").is(finder.getId())
                        .and("status").is(RequestStatus.PENDING)),
                new Update()
                        .set("status", RequestStatus.REJECTED)
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                ItemRequest.class
        );
        if (saved == null) {
            throw new IllegalArgumentException("Only pending requests can be managed");
        }

        notifyRequestEvent(
                saved.getClaimantId(),
                "Claim Request Rejected",
                "The finder has rejected your claim request.",
                "REQUEST_REJECTED",
                saved.getId()
        );

        return mapToResponse(saved);
    }

    // 8. Finder confirms physical handover (atomic conditional update)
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

        ItemRequest updated = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(request.getId())
                        .and("finderId").is(finder.getId())
                        .and("status").is(RequestStatus.ACCEPTED)
                        .and("finderHandoverConfirmed").ne(true)),
                new Update()
                        .set("finderHandoverConfirmed", true)
                        .set("handoverConfirmedAt", now)
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                ItemRequest.class
        );
        if (updated == null) {
            throw new IllegalArgumentException("Handover has already been confirmed");
        }

        ItemRequest completed = tryCompleteReturnAtomically(updated, now);
        if (completed != null) {
            return mapToResponse(completed);
        }

        ItemRequest latest = getRequest(request.getId());
        if (latest.getStatus() == RequestStatus.ACCEPTED) {
            notifyRequestEvent(
                    latest.getClaimantId(),
                    "Item Handover Confirmed",
                    "The finder has confirmed handing over the item. Please confirm receipt once you have received it.",
                    "HANDOVER_CONFIRMED",
                    latest.getId()
            );
        }

        return mapToResponse(latest);
    }

    // 9. Claimant confirms receipt (atomic conditional update)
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

        ItemRequest updated = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(request.getId())
                        .and("claimantId").is(claimant.getId())
                        .and("status").is(RequestStatus.ACCEPTED)
                        .and("claimantReceiptConfirmed").ne(true)),
                new Update()
                        .set("claimantReceiptConfirmed", true)
                        .set("receiptConfirmedAt", now)
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                ItemRequest.class
        );
        if (updated == null) {
            throw new IllegalArgumentException("Receipt has already been confirmed");
        }

        ItemRequest completed = tryCompleteReturnAtomically(updated, now);
        if (completed != null) {
            return mapToResponse(completed);
        }

        ItemRequest latest = getRequest(request.getId());
        if (latest.getStatus() == RequestStatus.ACCEPTED) {
            notifyRequestEvent(
                    latest.getFinderId(),
                    "Item Receipt Confirmed",
                    "The claimant has confirmed receiving the item. Waiting for your handover confirmation to complete the return.",
                    "RECEIPT_CONFIRMED",
                    latest.getId()
            );
        }

        return mapToResponse(latest);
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
        String cleanNotes = scheduleRequest.getNotes() == null || scheduleRequest.getNotes().isBlank()
                ? null
                : scheduleRequest.getNotes().trim();

        ItemRequest saved = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(request.getId())
                        .and("status").is(RequestStatus.ACCEPTED)),
                new Update()
                        .set("scheduledLocation", scheduleRequest.getLocation().name())
                        .set("scheduledAt", scheduleRequest.getScheduledAt())
                        .set("scheduledByUserId", actor.getId())
                        .set("scheduledByName", actor.getName())
                        .set("scheduledNotes", cleanNotes)
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                ItemRequest.class
        );
        if (saved == null) {
            throw new IllegalArgumentException("Return coordination is allowed only for accepted requests");
        }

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

        ItemRequest updated = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(request.getId())
                        .and("finderId").is(finder.getId())
                        .and("status").is(RequestStatus.ACCEPTED)),
                new Update()
                        .set("qrTokenHash", sha256Hex(rawToken))
                        .set("qrTokenExpiresAt", expiresAt)
                        .set("qrTokenUsed", false)
                        .unset("qrTokenUsedAt")
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                ItemRequest.class
        );
        if (updated == null) {
            throw new IllegalArgumentException("Return confirmation is allowed only for accepted requests");
        }

        String qrPayload = QR_PREFIX + updated.getId() + ":" + rawToken;
        return new QrTokenResponse(updated.getId(), qrPayload, expiresAt, ttlMinutes * 60L);
    }

    // 9c. Claimant scans the finder's QR code to verify physical handover atomically and complete return once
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

        String actualHash = sha256Hex(rawToken);
        byte[] expectedBytes = request.getQrTokenHash().getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = actualHash.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
            throw new IllegalArgumentException("Invalid QR code");
        }

        LocalDateTime handoverTs = request.getHandoverConfirmedAt() != null ? request.getHandoverConfirmedAt() : now;
        LocalDateTime receiptTs = request.getReceiptConfirmedAt() != null ? request.getReceiptConfirmedAt() : now;

        ItemRequest completed = executeWithTransactionFallback(() -> {
            ItemRequest locked = mongoTemplate.findAndModify(
                    Query.query(Criteria.where("_id").is(parsedRequestId)
                            .and("claimantId").is(claimant.getId())
                            .and("status").is(RequestStatus.ACCEPTED)
                            .and("qrTokenUsed").ne(true)
                            .and("qrTokenHash").is(actualHash)
                            .and("qrTokenExpiresAt").gte(now)),
                    new Update()
                            .set("qrTokenUsed", true)
                            .set("qrTokenUsedAt", now)
                            .set("finderHandoverConfirmed", true)
                            .set("claimantReceiptConfirmed", true)
                            .set("handoverConfirmedAt", handoverTs)
                            .set("receiptConfirmedAt", receiptTs)
                            .set("status", RequestStatus.COMPLETED)
                            .set("completedAt", now)
                            .set("updatedAt", now),
                    FindAndModifyOptions.options().returnNew(true),
                    ItemRequest.class
            );

            if (locked == null) {
                throw new IllegalArgumentException("This QR code has already been used or the handover is already completed");
            }

            finalizeAssociatedRecordsAndReward(locked, now);
            return locked;
        });

        return mapToResponse(completed);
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

    // 10. Atomically complete return once when both parties have confirmed
    private ItemRequest tryCompleteReturnAtomically(
            ItemRequest request,
            LocalDateTime now
    ) {
        if (!request.isFinderHandoverConfirmed() || !request.isClaimantReceiptConfirmed()) {
            return null;
        }

        return executeWithTransactionFallback(() -> {
            ItemRequest completed = mongoTemplate.findAndModify(
                    Query.query(Criteria.where("_id").is(request.getId())
                            .and("status").is(RequestStatus.ACCEPTED)
                            .and("finderHandoverConfirmed").is(true)
                            .and("claimantReceiptConfirmed").is(true)),
                    new Update()
                            .set("status", RequestStatus.COMPLETED)
                            .set("completedAt", now)
                            .set("updatedAt", now),
                    FindAndModifyOptions.options().returnNew(true),
                    ItemRequest.class
            );
            if (completed == null) {
                return null;
            }

            finalizeAssociatedRecordsAndReward(completed, now);
            return completed;
        });
    }

    private <T> T executeWithTransactionFallback(java.util.function.Supplier<T> action) {
        if (transactionManager == null) {
            return action.get();
        }
        try {
            return new TransactionTemplate(transactionManager).execute(status -> action.get());
        } catch (RuntimeException ex) {
            if (isStandaloneNoTransactionError(ex)) {
                return action.get();
            }
            if (isWriteConflictError(ex)) {
                throw new OptimisticLockingFailureException("Concurrent modification detected. Please retry.", ex);
            }
            throw ex;
        }
    }

    private boolean isStandaloneNoTransactionError(Throwable throwable) {
        Throwable cursor = throwable;
        while (cursor != null) {
            String msg = cursor.getMessage();
            if (msg != null && (msg.contains("Transaction numbers are only allowed on a replica set")
                    || msg.contains("Sessions are not supported by the MongoDB cluster"))) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private boolean isWriteConflictError(Throwable throwable) {
        Throwable cursor = throwable;
        while (cursor != null) {
            String msg = cursor.getMessage();
            if (msg != null && (msg.contains("WriteConflict") || msg.contains("TransientTransactionError"))) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private void finalizeAssociatedRecordsAndReward(
            ItemRequest completed,
            LocalDateTime now
    ) {
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(completed.getFoundItemId())
                        .and("status").is("CLAIMED")),
                new Update()
                        .set("status", "RETURNED")
                        .set("archived", true)
                        .set("archivedAt", now)
                        .set("updatedAt", now),
                FoundItem.class
        );

        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(completed.getLostReportId())
                        .and("status").is("MATCHED")),
                new Update()
                        .set("status", "CLOSED")
                        .set("archived", true)
                        .set("archivedAt", now)
                        .set("updatedAt", now),
                LostReport.class
        );

        matchingService.removeMatchesForFoundItem(completed.getFoundItemId());
        matchingService.removeMatchesForLostReport(completed.getLostReportId());
        awardPointsForCompletedReturn(completed);
        notifyReturnCompleted(completed);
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
