
package com.traceback.traceback.controller;

import com.traceback.traceback.dto.NotificationResponse;
import com.traceback.traceback.service.NotificationService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(
            NotificationService notificationService
    ) {
        this.notificationService = notificationService;
    }

    // Get all notifications
    @GetMapping
    public ResponseEntity<List<NotificationResponse>> getAllNotifications(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                notificationService.getAllNotifications(
                        authentication.getName()
                )
        );
    }

    // Get unread notifications
    @GetMapping("/unread")
    public ResponseEntity<List<NotificationResponse>> getUnreadNotifications(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                notificationService.getUnreadNotifications(
                        authentication.getName()
                )
        );
    }

    // Get unread notification count
    @GetMapping("/unread/count")
    public ResponseEntity<Map<String, Long>> getUnreadCount(
            Authentication authentication
    ) {

        long count = notificationService.getUnreadCount(
                authentication.getName()
        );

        return ResponseEntity.ok(
                Map.of("unreadCount", count)
        );
    }

    // Mark one notification as read
    @PutMapping("/{id}/read")
    public ResponseEntity<NotificationResponse> markAsRead(
            @PathVariable String id,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                notificationService.markAsRead(
                        id,
                        authentication.getName()
                )
        );
    }

    // Mark all notifications as read
    @PutMapping("/read-all")
    public ResponseEntity<Map<String, String>> markAllAsRead(
            Authentication authentication
    ) {

        notificationService.markAllAsRead(
                authentication.getName()
        );

        return ResponseEntity.ok(
                Map.of("message", "All notifications marked as read")
        );
    }
}
