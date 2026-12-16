package com.traceback.traceback.service;

import com.traceback.traceback.dto.PointTransactionResponse;
import com.traceback.traceback.dto.PointsSummaryResponse;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.PointTransaction;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.PointTransactionRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class PointsService {

    public static final String ACTION_FOUND_ITEM = "FOUND_ITEM_REPORTED";
    public static final String ACTION_RETURN_FINDER = "ITEM_RETURNED_FINDER";

    private final PointTransactionRepository pointTransactionRepository;
    private final UserRepository userRepository;
    private final MongoTemplate mongoTemplate;

    @Value("${app.points.found-item-reported:5}")
    private int foundItemPoints;

    @Value("${app.points.return-completed-finder:25}")
    private int returnFinderPoints;

    public PointsService(
            PointTransactionRepository pointTransactionRepository,
            UserRepository userRepository,
            MongoTemplate mongoTemplate
    ) {
        this.pointTransactionRepository = pointTransactionRepository;
        this.userRepository = userRepository;
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * Awards +5 points to the finder when registering a found item.
     */
    public void awardFoundItemReported(User finder, FoundItem item) {
        if (finder == null || item == null || item.getId() == null) {
            return;
        }
        awardPointsOnce(
                finder.getId(),
                foundItemPoints,
                ACTION_FOUND_ITEM,
                item.getId(),
                "Reported found item " + item.getFoundNumber() + ": " + item.getTitle()
        );
    }

    /**
     * Awards +25 additional points only to the finder once a return workflow reaches COMPLETED.
     * The claimant / lost-item reporter receives 0 points.
     */
    public void awardReturnCompleted(ItemRequest request, FoundItem foundItem, LostReportSummary lostSummary) {
        if (request == null || request.getStatus() != RequestStatus.COMPLETED) {
            return;
        }
        if (!request.isFinderHandoverConfirmed() || !request.isClaimantReceiptConfirmed()) {
            return;
        }

        String foundDesc = foundItem != null
                ? foundItem.getFoundNumber() + " (" + foundItem.getTitle() + ")"
                : request.getFoundItemId();

        awardPointsOnce(
                request.getFinderId(),
                returnFinderPoints,
                ACTION_RETURN_FINDER,
                request.getId(),
                "Completed return of found item " + foundDesc + " to its rightful owner"
        );
    }

    private void awardPointsOnce(
            String userId,
            int points,
            String actionType,
            String referenceId,
            String description
    ) {
        if (userId == null || points <= 0 || referenceId == null) {
            return;
        }

        if (pointTransactionRepository.existsByUserIdAndActionTypeAndReferenceId(
                userId, actionType, referenceId)) {
            return;
        }

        if (!userRepository.existsById(userId)) {
            return;
        }

        PointTransaction tx = new PointTransaction();
        tx.setUserId(userId);
        tx.setPoints(points);
        tx.setActionType(actionType);
        tx.setReferenceId(referenceId);
        tx.setDescription(description);
        tx.setCreatedAt(LocalDateTime.now());

        try {
            pointTransactionRepository.save(tx);
        } catch (DuplicateKeyException ignored) {
            return;
        }

        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(userId)),
                new Update()
                        .inc("totalPoints", points)
                        .set("updatedAt", LocalDateTime.now()),
                User.class
        );
    }

    public PointsSummaryResponse getMyPoints(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        List<PointTransactionResponse> transactions = pointTransactionRepository
                .findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(tx -> new PointTransactionResponse(
                        tx.getId(),
                        tx.getPoints(),
                        tx.getActionType(),
                        tx.getReferenceId(),
                        tx.getDescription(),
                        tx.getCreatedAt()
                ))
                .toList();

        return new PointsSummaryResponse(
                user.getTotalPoints(),
                foundItemPoints,
                returnFinderPoints,
                transactions
        );
    }

    public void deleteUserPoints(String userId) {
        if (userId != null) {
            pointTransactionRepository.deleteByUserId(userId);
        }
    }

    public static class LostReportSummary {
        private final String number;
        private final String title;

        public LostReportSummary(String number, String title) {
            this.number = number;
            this.title = title;
        }
    }
}
