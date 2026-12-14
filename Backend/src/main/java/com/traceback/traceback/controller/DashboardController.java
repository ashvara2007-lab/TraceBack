package com.traceback.traceback.controller;

import com.traceback.traceback.dto.DashboardSummaryResponse;
import com.traceback.traceback.dto.NotificationResponse;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.UserRepository;
import com.traceback.traceback.service.MatchingService;
import com.traceback.traceback.service.NotificationService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final UserRepository userRepository;
    private final LostReportRepository lostReportRepository;
    private final FoundItemRepository foundItemRepository;
    private final ItemRequestRepository itemRequestRepository;
    private final MatchingService matchingService;
    private final NotificationService notificationService;

    public DashboardController(
            UserRepository userRepository,
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            ItemRequestRepository itemRequestRepository,
            MatchingService matchingService,
            NotificationService notificationService
    ) {
        this.userRepository = userRepository;
        this.lostReportRepository = lostReportRepository;
        this.foundItemRepository = foundItemRepository;
        this.itemRequestRepository = itemRequestRepository;
        this.matchingService = matchingService;
        this.notificationService = notificationService;
    }

    @GetMapping("/summary")
    public ResponseEntity<DashboardSummaryResponse> getSummary(
            Authentication authentication
    ) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        long activeLost = lostReportRepository.findAll().stream()
                .filter(r -> !r.isArchived() && "OPEN".equals(r.getStatus()))
                .count();

        long activeFound = foundItemRepository.findAll().stream()
                .filter(f -> !f.isArchived() && "AVAILABLE".equals(f.getStatus()))
                .count();

        long potentialMatches = matchingService.getMyMatches(email).size();

        long pendingSent = itemRequestRepository.findByClaimantId(user.getId()).stream()
                .filter(r -> r.getStatus() == RequestStatus.PENDING)
                .count();

        long pendingReceived = itemRequestRepository.findByFinderIdAndStatus(
                user.getId(),
                RequestStatus.PENDING
        ).size();

        long unread = notificationService.getUnreadCount(email);
        List<NotificationResponse> unreadList = notificationService.getUnreadNotifications(email);
        long unreadMatches = unreadList.stream()
                .filter(n -> "MATCH_FOUND".equals(n.getType()))
                .count();
        long unreadRequests = unreadList.stream()
                .filter(n -> n.getType() != null && !"MATCH_FOUND".equals(n.getType()))
                .count();

        List<NotificationResponse> recentActivity = notificationService.getAllNotifications(email)
                .stream()
                .limit(5)
                .toList();

        DashboardSummaryResponse summary = new DashboardSummaryResponse(
                activeLost,
                activeFound,
                potentialMatches,
                pendingSent + pendingReceived,
                user.getTotalPoints(),
                unread,
                recentActivity
        );
        summary.setUnreadMatchNotifications(unreadMatches);
        summary.setUnreadRequestNotifications(unreadRequests);
        return ResponseEntity.ok(summary);
    }
}
