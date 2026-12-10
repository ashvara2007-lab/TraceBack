
package com.traceback.traceback.service;

import com.traceback.traceback.dto.NotificationResponse;
import com.traceback.traceback.exception.ReportNotFoundException;

import com.traceback.traceback.model.Notification;
import com.traceback.traceback.model.User;

import com.traceback.traceback.repository.NotificationRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(
            NotificationRepository notificationRepository,
            UserRepository userRepository
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    // Create a notification for a user
    public void createNotification(
            String recipientId,
            String title,
            String message,
            String type,
            String relatedRequestId
    ) {
        createNotification(recipientId, title, message, type, relatedRequestId, null, null);
    }

    public void createNotification(
            String recipientId,
            String title,
            String message,
            String type,
            String relatedRequestId,
            String relatedLostReportId,
            String relatedFoundItemId
    ) {

        Notification notification = new Notification();

        notification.setRecipientId(recipientId);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setType(type);
        notification.setRelatedRequestId(relatedRequestId);
        notification.setRelatedLostReportId(relatedLostReportId);
        notification.setRelatedFoundItemId(relatedFoundItemId);
        notification.setRead(false);
        notification.setCreatedAt(LocalDateTime.now());

        notificationRepository.save(notification);
    }

    // Get all notifications belonging to the logged-in user
    public List<NotificationResponse> getAllNotifications(String email) {

        User user = getUser(email);

        return notificationRepository
                .findByRecipientIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // Get unread notifications
    public List<NotificationResponse> getUnreadNotifications(
            String email
    ) {

        User user = getUser(email);

        return notificationRepository
                .findByRecipientIdAndReadFalseOrderByCreatedAtDesc(
                        user.getId()
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // Get unread notification count
    public long getUnreadCount(String email) {

        User user = getUser(email);

        return notificationRepository
                .countByRecipientIdAndReadFalse(user.getId());
    }

    // Mark one notification as read
    public NotificationResponse markAsRead(
            String notificationId,
            String email
    ) {

        User user = getUser(email);

        Notification notification = notificationRepository
                .findByIdAndRecipientId(notificationId, user.getId())
                .orElseThrow(() ->
                        new ReportNotFoundException(
                                "Notification not found"
                        )
                );

        notification.setRead(true);

        return mapToResponse(
                notificationRepository.save(notification)
        );
    }

    // Mark all notifications as read
    public void markAllAsRead(String email) {

        User user = getUser(email);

        List<Notification> notifications =
                notificationRepository
                        .findByRecipientIdAndReadFalseOrderByCreatedAtDesc(
                                user.getId()
                        );

        for (Notification notification : notifications) {
            notification.setRead(true);
        }

        notificationRepository.saveAll(notifications);
    }

    private User getUser(String email) {

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );
    }

    private NotificationResponse mapToResponse(
            Notification notification
    ) {

        return new NotificationResponse(
                notification.getId(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getType(),
                notification.getRelatedRequestId(),
                notification.getRelatedLostReportId(),
                notification.getRelatedFoundItemId(),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
