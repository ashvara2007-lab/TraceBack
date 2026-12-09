
package com.traceback.traceback.repository;

import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.ItemCategory;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface LostReportRepository
        extends MongoRepository<LostReport, String> {

    List<LostReport> findByUserId(String userId);

    List<LostReport> findByCategory(ItemCategory category);

    List<LostReport> findByStatus(String status);

    Optional<LostReport> findByImageId(String imageId);

}
