package com.traceback.traceback.repository;

import com.traceback.traceback.model.ItemMatch;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ItemMatchRepository extends MongoRepository<ItemMatch, String> {

    Optional<ItemMatch> findByLostReportIdAndFoundItemId(String lostReportId, String foundItemId);

    List<ItemMatch> findByLostOwnerIdOrderByMatchScoreDesc(String lostOwnerId);

    List<ItemMatch> findByLostReportIdOrderByMatchScoreDesc(String lostReportId);

    boolean existsByLostOwnerIdAndFoundItemId(String lostOwnerId, String foundItemId);

    long countByLostOwnerId(String lostOwnerId);

    void deleteByLostReportId(String lostReportId);

    void deleteByFoundItemId(String foundItemId);
}
