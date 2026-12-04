
package com.traceback.traceback.repository;

import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.RequestStatus;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ItemRequestRepository
        extends MongoRepository<ItemRequest, String> {

    List<ItemRequest> findByClaimantId(String claimantId);

    List<ItemRequest> findByFinderId(String finderId);

    List<ItemRequest> findByFinderIdAndStatus(
            String finderId,
            RequestStatus status
    );

    boolean existsByLostReportIdAndFoundItemId(
            String lostReportId,
            String foundItemId
    );

    boolean existsByFoundItemIdAndStatus(
            String foundItemId,
            RequestStatus status
    );

    List<ItemRequest> findByFoundItemIdAndStatus(
            String foundItemId,
            RequestStatus status
    );
}
