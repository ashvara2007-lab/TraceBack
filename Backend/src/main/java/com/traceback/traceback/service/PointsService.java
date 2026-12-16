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

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class PointsService {

    public static final String ACTION_FOUND_ITEM = "FOUND_ITEM_REPORTED";
    public static final String ACTION_RETURN_FINDER = "ITEM_RETURNED_FINDER";

    private final PointTransactionRepository pointTransactionRepository;
    private final UserRepository userRepository;
    private final MongoTemplate mongoTemplate;
    private final PlatformTransactionManager transactionManager;

    @Value("${app.points.found-item-reported:5}")
    private int foundItemPoints = 5;

    @Value("${app.points.return-completed-finder:25}")
    private int returnFinderPoints = 25;

    public PointsService(
            PointTransactionRepository pointTransactionRepository,
            UserRepository userRepository,
            MongoTemplate mongoTemplate
    ) {
        this(pointTransactionRepository, userRepository, mongoTemplate, (PlatformTransactionManager) null);
    }

    @Autowired
    public PointsService(
            PointTransactionRepository pointTransactionRepository,
            UserRepository userRepository,
            MongoTemplate mongoTemplate,
            ObjectProvider<PlatformTransactionManager> transactionManagerProvider
    ) {
        this(
                pointTransactionRepository,
                userRepository,
                mongoTemplate,
                transactionManagerProvider != null ? transactionManagerProvider.getIfAvailable() : null
        );
    }

    public PointsService(
            PointTransactionRepository pointTransactionRepository,
            UserRepository userRepository,
            MongoTemplate mongoTemplate,
            PlatformTransactionManager transactionManager
    ) {
        this.pointTransactionRepository = pointTransactionRepository;
        this.userRepository = userRepository;
        this.mongoTemplate = mongoTemplate;
        this.transactionManager = transactionManager;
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

    /**
     * Recovers any pending ledger transactions whose balance update did not yet complete
     * (e.g. crash between inserting a non-transactional ledger entry and updating User.totalPoints).
     */
    public int reconcilePendingLedgerEntries(String userId) {
        if (userId == null || userId.isBlank()) {
            return 0;
        }
        List<PointTransaction> pending = mongoTemplate.find(
                Query.query(Criteria.where("userId").is(userId).and("balanceApplied").is(false)),
                PointTransaction.class
        );
        if (pending == null || pending.isEmpty()) {
            return 0;
        }
        int recoveredCount = 0;
        for (PointTransaction entry : pending) {
            PointTransaction claimed = mongoTemplate.findAndModify(
                    Query.query(Criteria.where("_id").is(entry.getId()).and("balanceApplied").is(false)),
                    new Update().set("balanceApplied", true),
                    FindAndModifyOptions.options().returnNew(true),
                    PointTransaction.class
            );
            if (claimed != null && claimed.getPoints() > 0) {
                incrementUserBalanceAtomically(userId, claimed.getPoints());
                recoveredCount++;
            }
        }
        return recoveredCount;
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

        // Recover any previously aborted ledger entries before awarding new points
        reconcilePendingLedgerEntries(userId);

        if (pointTransactionRepository.existsByUserIdAndActionTypeAndReferenceId(
                userId, actionType, referenceId)) {
            return;
        }

        if (!userRepository.existsById(userId)) {
            return;
        }

        executeWithTransactionFallback(() -> {
            PointTransaction tx = new PointTransaction();
            tx.setUserId(userId);
            tx.setPoints(points);
            tx.setActionType(actionType);
            tx.setReferenceId(referenceId);
            tx.setDescription(description);
            tx.setBalanceApplied(false);
            tx.setCreatedAt(LocalDateTime.now());

            PointTransaction saved;
            try {
                saved = pointTransactionRepository.save(tx);
            } catch (DuplicateKeyException ignored) {
                return;
            }

            applyLedgerEntryToBalance(saved);
        });
    }

    private void applyLedgerEntryToBalance(PointTransaction saved) {
        if (saved == null || Boolean.TRUE.equals(saved.getBalanceApplied())) {
            return;
        }
        incrementUserBalanceAtomically(saved.getUserId(), saved.getPoints());
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(saved.getId()).and("balanceApplied").is(false)),
                new Update().set("balanceApplied", true),
                PointTransaction.class
        );
    }

    private void incrementUserBalanceAtomically(String userId, int points) {
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(userId)),
                new Update()
                        .inc("totalPoints", points)
                        .set("updatedAt", LocalDateTime.now()),
                User.class
        );
    }

    private void executeWithTransactionFallback(Runnable action) {
        if (transactionManager == null) {
            action.run();
            return;
        }
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
        } catch (RuntimeException ex) {
            if (isStandaloneNoTransactionError(ex)) {
                action.run();
            } else {
                throw ex;
            }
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

    public PointsSummaryResponse getMyPoints(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (reconcilePendingLedgerEntries(user.getId()) > 0) {
            user = userRepository.findById(user.getId()).orElse(user);
        }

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
