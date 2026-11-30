package com.traceback.traceback.repository;

import com.traceback.traceback.model.FoundItem;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface FoundItemRepository extends MongoRepository<FoundItem, String> {

    List<FoundItem> findByUserId(String userId);

    List<FoundItem> findByCategory(
            com.traceback.traceback.model.ItemCategory category
    );

    List<FoundItem> findByStatus(String status);
}