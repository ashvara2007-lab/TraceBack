
package com.traceback.traceback.repository;

import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.ItemCategory;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface LostReportRepository
        extends MongoRepository<LostReport, String> {

    List<LostReport> findByUserId(String userId);

    List<LostReport> findByCategory(ItemCategory category);

    List<LostReport> findByStatus(String status);

    @Query("{ 'archived': { '$ne': true }, 'status': { '$ne': 'CLOSED' } }")
    List<LostReport> findAllActiveReports();

    @Query(value = "{ 'status': ?0, 'archived': { '$ne': true } }", count = true)
    long countActiveByStatus(String status);

    @Query("{ 'status': ?0, 'archived': { '$ne': true }, 'lostDate': { '$gte': ?1, '$lte': ?2 } }")
    List<LostReport> findActiveCandidatesInDateWindow(
            String status,
            LocalDateTime startDate,
            LocalDateTime endDate
    );

    Optional<LostReport> findByImageId(String imageId);

}
