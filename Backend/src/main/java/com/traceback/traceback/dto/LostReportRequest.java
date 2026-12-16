
package com.traceback.traceback.dto;

import com.traceback.traceback.model.CampusLocation;
import com.traceback.traceback.model.ItemCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public class LostReportRequest {

    @NotBlank(message = "Item title is required")
    @Size(max = 120, message = "Item title must not exceed 120 characters")
    private String title;

    @NotBlank(message = "Description is required")
    @Size(max = 2000, message = "Description must not exceed 2000 characters")
    private String description;

    @Size(max = 80, message = "Brand must not exceed 80 characters")
    private String brand;

    @Size(max = 1000, message = "Distinguishing features must not exceed 1000 characters")
    private String distinguishingFeatures;

    @NotNull(message = "Category is required")
    private ItemCategory category;

    @NotNull(message = "Campus location is required")
    private CampusLocation location;

    @NotNull(message = "Lost date is required")
    private LocalDateTime lostDate;

    public LostReportRequest() {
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

    public LocalDateTime getLostDate() {
        return lostDate;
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

    public void setLostDate(LocalDateTime lostDate) {
        this.lostDate = lostDate;
    }
}
