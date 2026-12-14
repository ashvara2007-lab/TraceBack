package com.traceback.traceback.dto;

import com.traceback.traceback.model.CampusLocation;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public class HandoverScheduleRequest {

    @NotNull(message = "Campus meetup location is required")
    private CampusLocation location;

    @NotNull(message = "Meetup date and time is required")
    private LocalDateTime scheduledAt;

    @Size(max = 250, message = "Notes cannot exceed 250 characters")
    private String notes;

    public HandoverScheduleRequest() {
    }

    public CampusLocation getLocation() {
        return location;
    }

    public LocalDateTime getScheduledAt() {
        return scheduledAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setLocation(CampusLocation location) {
        this.location = location;
    }

    public void setScheduledAt(LocalDateTime scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
