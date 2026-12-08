
package com.traceback.traceback.repository;

import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemCategory;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface FoundItemRepository
        extends MongoRepository<FoundItem, String> {

    List<FoundItem> findByUserId(String userId);

    List<FoundItem> findByCategory(ItemCategory category);

    List<FoundItem> findByStatus(String status);

    Optional<FoundItem> findByImageId(String imageId);

    @Query("{ 'category': ?0, 'location': ?1, 'foundDate': { '$gte': ?2, '$lt': ?3 }, 'status': ?4 }")
    List<FoundItem> findMatchingItems(
            ItemCategory category,
            String location,
            LocalDateTime startDate,
            LocalDateTime endDate,
            String status
    );
}
