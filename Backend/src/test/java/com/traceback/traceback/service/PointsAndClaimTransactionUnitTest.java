package com.traceback.traceback.service;

import com.traceback.traceback.dto.PointsSummaryResponse;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.OwnershipVerificationStatus;
import com.traceback.traceback.model.PointTransaction;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.PointTransactionRepository;
import com.traceback.traceback.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PointsAndClaimTransactionUnitTest {

    @Test
    void pointsLedgerRecovery_recoversUnappliedBalanceExactlyOnce() {
        PointTransactionRepository txRepo = mock(PointTransactionRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);

        PointsService pointsService = new PointsService(txRepo, userRepo, mongoTemplate);

        User finder = new User("Finder", "finder@campus.edu", "hash");
        finder.setId("finder-1");
        finder.setTotalPoints(5);

        PointTransaction crashedPendingTx = new PointTransaction();
        crashedPendingTx.setId("tx-unapplied-1");
        crashedPendingTx.setUserId("finder-1");
        crashedPendingTx.setPoints(25);
        crashedPendingTx.setActionType(PointsService.ACTION_RETURN_FINDER);
        crashedPendingTx.setReferenceId("req-1");
        crashedPendingTx.setBalanceApplied(false);
        crashedPendingTx.setCreatedAt(LocalDateTime.now());

        User updatedFinder = new User("Finder", "finder@campus.edu", "hash");
        updatedFinder.setId("finder-1");
        updatedFinder.setTotalPoints(30);

        when(userRepo.findByEmail("finder@campus.edu")).thenReturn(Optional.of(finder), Optional.of(updatedFinder));
        when(mongoTemplate.find(any(Query.class), eq(PointTransaction.class)))
                .thenReturn(List.of(crashedPendingTx))
                .thenReturn(List.of()); // already recovered on 2nd call

        PointTransaction claimed = new PointTransaction();
        claimed.setId("tx-unapplied-1");
        claimed.setPoints(25);
        claimed.setBalanceApplied(true);
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(PointTransaction.class)))
                .thenReturn(claimed);

        when(userRepo.findById("finder-1")).thenReturn(Optional.of(updatedFinder));
        when(txRepo.findByUserIdOrderByCreatedAtDesc("finder-1")).thenReturn(List.of(claimed));

        PointsSummaryResponse summary1 = pointsService.getMyPoints("finder@campus.edu");
        PointsSummaryResponse summary2 = pointsService.getMyPoints("finder@campus.edu");

        assertThat(summary1.getTotalPoints()).isEqualTo(30);
        assertThat(summary2.getTotalPoints()).isEqualTo(30);
        // Exactly ONE $inc update on User + ONE findAndModify claim even across repeated calls
        verify(mongoTemplate, times(1)).updateFirst(any(Query.class), any(Update.class), eq(User.class));
    }

    @Test
    void pointsTransaction_rollsBackWhenCrashOccursBetweenLedgerSaveAndBalanceUpdate() {
        PointTransactionRepository txRepo = mock(PointTransactionRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
        SimpleTransactionStatus txStatus = new SimpleTransactionStatus();

        when(txManager.getTransaction(any(TransactionDefinition.class))).thenReturn(txStatus);

        PointsService pointsService = new PointsService(txRepo, userRepo, mongoTemplate, txManager);

        User finder = new User("Finder", "finder@campus.edu", "hash");
        finder.setId("finder-1");
        FoundItem found = new FoundItem();
        found.setId("found-1");
        found.setFoundNumber("FOUND-0001");
        found.setTitle("Wallet");

        when(mongoTemplate.find(any(Query.class), eq(PointTransaction.class))).thenReturn(List.of());
        when(txRepo.existsByUserIdAndActionTypeAndReferenceId("finder-1", PointsService.ACTION_FOUND_ITEM, "found-1"))
                .thenReturn(false);
        when(userRepo.existsById("finder-1")).thenReturn(true);
        when(txRepo.save(any(PointTransaction.class))).thenAnswer(inv -> {
            PointTransaction saved = inv.getArgument(0);
            saved.setId("tx-1");
            return saved;
        });
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(User.class)))
                .thenThrow(new RuntimeException("Simulated DB failure before balance update"));

        assertThatThrownBy(() -> pointsService.awardFoundItemReported(finder, found))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Simulated DB failure");

        verify(txManager, times(1)).rollback(txStatus);
    }

    @Test
    void acceptRequest_compensatesWhenLostReportUpdateFailsMidway() {
        ItemRequestRepository reqRepo = mock(ItemRequestRepository.class);
        LostReportRepository lostRepo = mock(LostReportRepository.class);
        FoundItemRepository foundRepo = mock(FoundItemRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        NotificationService notifService = mock(NotificationService.class);
        MatchingService matchingService = mock(MatchingService.class);
        PointsService pointsService = mock(PointsService.class);

        ItemRequestService service = new ItemRequestService(
                reqRepo, lostRepo, foundRepo, userRepo, mongoTemplate, notifService, matchingService, pointsService
        );

        User finder = new User("Finder", "finder@campus.edu", "hash");
        finder.setId("finder-1");
        ItemRequest req = new ItemRequest();
        req.setId("req-1");
        req.setFinderId("finder-1");
        req.setClaimantId("claimant-1");
        req.setFoundItemId("found-1");
        req.setLostReportId("lost-1");
        req.setStatus(RequestStatus.PENDING);
        req.setVerificationStatus(OwnershipVerificationStatus.VERIFIED);

        LostReport lost = new LostReport();
        lost.setId("lost-1");
        lost.setUserId("claimant-1");
        lost.setStatus("OPEN");

        FoundItem found = new FoundItem();
        found.setId("found-1");
        found.setUserId("finder-1");
        found.setStatus("AVAILABLE");

        when(userRepo.findByEmail("finder@campus.edu")).thenReturn(Optional.of(finder));
        when(reqRepo.findById("req-1")).thenReturn(Optional.of(req));
        when(lostRepo.findById("lost-1")).thenReturn(Optional.of(lost));
        when(foundRepo.findById("found-1")).thenReturn(Optional.of(found));

        FoundItem claimedFound = new FoundItem();
        claimedFound.setId("found-1");
        claimedFound.setStatus("CLAIMED");
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(FoundItem.class)))
                .thenReturn(claimedFound);
        // Simulate lost report already matched / unavailable mid-way
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(LostReport.class)))
                .thenReturn(null);

        assertThatThrownBy(() -> service.acceptRequest("req-1", "finder@campus.edu"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Lost Report is no longer open");

        // Compensating rollback restores FoundItem back to AVAILABLE
        verify(mongoTemplate, times(1)).updateFirst(any(Query.class), any(Update.class), eq(FoundItem.class));
    }
}
