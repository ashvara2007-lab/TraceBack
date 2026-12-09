
package com.traceback.traceback.dto;

import com.traceback.traceback.model.ItemCategory;

import java.time.LocalDateTime;

public class MatchingResponse {

    private String foundItemId;
    private String foundNumber;
    private String title;
    private String description;
    private ItemCategory category;
    private String location;
    private LocalDateTime foundDate;

    public MatchingResponse(
            String foundItemId,
            String foundNumber,
            String title,
            String description,
            ItemCategory category,
            String location,
            LocalDateTime foundDate
    ) {
        this.foundItemId = foundItemId;
        this.foundNumber = foundNumber;
        this.title = title;
        this.description = description;
        this.category = category;
        this.location = location;
        this.foundDate = foundDate;
    }

    public String getFoundItemId() {
        return foundItemId;
    }

    public String getFoundNumber() {
        return foundNumber;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public String getLocation() {
        return location;
    }

    public LocalDateTime getFoundDate() {
        return foundDate;
    }
}
