package com.traceback.traceback.dto;

import java.util.List;

public class DashboardSummaryResponse {

    private long activeLostReports;
    private long activeFoundReports;
    private long potentialMatches;
    private long pendingRequests;
    private int pointsEarned;
    private long unreadNotifications;
    private List<NotificationResponse> recentActivity;

    public DashboardSummaryResponse(
            long activeLostReports,
            long activeFoundReports,
            long potentialMatches,
            long pendingRequests,
            int pointsEarned,
            long unreadNotifications,
            List<NotificationResponse> recentActivity
    ) {
        this.activeLostReports = activeLostReports;
        this.activeFoundReports = activeFoundReports;
        this.potentialMatches = potentialMatches;
        this.pendingRequests = pendingRequests;
        this.pointsEarned = pointsEarned;
        this.unreadNotifications = unreadNotifications;
        this.recentActivity = recentActivity;
    }

    public long getActiveLostReports() {
        return activeLostReports;
    }

    public long getActiveFoundReports() {
        return activeFoundReports;
    }

    public long getPotentialMatches() {
        return potentialMatches;
    }

    public long getPendingRequests() {
        return pendingRequests;
    }

    public int getPointsEarned() {
        return pointsEarned;
    }

    public long getUnreadNotifications() {
        return unreadNotifications;
    }

    public List<NotificationResponse> getRecentActivity() {
        return recentActivity;
    }
}
