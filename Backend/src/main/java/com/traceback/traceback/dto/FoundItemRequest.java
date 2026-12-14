
package com.traceback.traceback.dto;

import com.traceback.traceback.model.CampusLocation;
import com.traceback.traceback.model.ItemCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public class FoundItemRequest {

    @NotBlank(message = "Item title is required")
    private String title;

    @NotBlank(message = "Description is required")
    private String description;

    private String brand;

    private String distinguishingFeatures;

    @NotNull(message = "Category is required")
    private ItemCategory category;

    @NotNull(message = "Campus location is required")
    private CampusLocation location;

    @NotNull(message = "Found date is required")
    private LocalDateTime foundDate;

    public FoundItemRequest() {
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getBrand() {
        return brand;
    }

    public String getDistinguishingFeatures() {
        return distinguishingFeatures;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public CampusLocation getLocation() {
        return location;
    }

    public LocalDateTime getFoundDate() {
        return foundDate;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public void setDistinguishingFeatures(String distinguishingFeatures) {
        this.distinguishingFeatures = distinguishingFeatures;
    }

    public void setCategory(ItemCategory category) {
        this.category = category;
    }

    public void setLocation(CampusLocation location) {
        this.location = location;
    }

    public void setFoundDate(LocalDateTime foundDate) {
        this.foundDate = foundDate;
    }
}
