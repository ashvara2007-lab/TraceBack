package com.traceback.traceback.repository;

import com.traceback.traceback.model.PointTransaction;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface PointTransactionRepository extends MongoRepository<PointTransaction, String> {

    boolean existsByUserIdAndActionTypeAndReferenceId(
            String userId,
            String actionType,
            String referenceId
    );

    List<PointTransaction> findByUserIdOrderByCreatedAtDesc(String userId);

    void deleteByUserId(String userId);
}
