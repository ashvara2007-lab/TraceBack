package com.traceback.traceback.repository;

import com.traceback.traceback.model.LostReport;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface LostReportRepository extends MongoRepository<LostReport, String> {

    List<LostReport> findByUserId(String userId);

    List<LostReport> findByCategory(
            com.traceback.traceback.model.ItemCategory category
    );

    List<LostReport> findByStatus(String status);
}