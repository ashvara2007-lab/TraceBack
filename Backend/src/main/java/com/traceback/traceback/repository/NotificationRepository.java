
package com.traceback.traceback.repository;

import com.traceback.traceback.model.Notification;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository
        extends MongoRepository<Notification, String> {

    List<Notification> findByRecipientIdOrderByCreatedAtDesc(
            String recipientId
    );

    List<Notification> findByRecipientIdAndReadFalseOrderByCreatedAtDesc(
            String recipientId
    );

    Optional<Notification> findByIdAndRecipientId(
            String id,
            String recipientId
    );

    long countByRecipientIdAndReadFalse(String recipientId);

    boolean existsByRecipientIdAndTypeAndRelatedLostReportIdAndRelatedFoundItemId(
            String recipientId,
            String type,
            String relatedLostReportId,
            String relatedFoundItemId
    );

    boolean existsByRecipientIdAndTypeAndRelatedRequestId(
            String recipientId,
            String type,
            String relatedRequestId
    );

    void deleteByRecipientId(String recipientId);
}
