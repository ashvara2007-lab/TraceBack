
package com.traceback.traceback.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ItemRequestRequest {

    @NotBlank(message = "Lost Report ID is required")
    private String lostReportId;

    @NotBlank(message = "Found Item ID is required")
    private String foundItemId;

    @NotBlank(message = "Ownership details are required")
    @Size(min = 10, max = 1000,
            message = "Ownership details must be between 10 and 1000 characters")
    private String ownershipDetails;

    public String getLostReportId() {
        return lostReportId;
    }

    public String getFoundItemId() {
        return foundItemId;
    }

    public String getOwnershipDetails() {
        return ownershipDetails;
    }

    public void setLostReportId(String lostReportId) {
        this.lostReportId = lostReportId;
    }

    public void setFoundItemId(String foundItemId) {
        this.foundItemId = foundItemId;
    }

    public void setOwnershipDetails(String ownershipDetails) {
        this.ownershipDetails = ownershipDetails;
    }
}
