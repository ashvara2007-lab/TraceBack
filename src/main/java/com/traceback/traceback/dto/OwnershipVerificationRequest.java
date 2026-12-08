
package com.traceback.traceback.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class OwnershipVerificationRequest {

    @NotNull(message = "Verification decision is required")
    private Boolean verified;

    @Size(max = 500, message = "Remarks cannot exceed 500 characters")
    private String remarks;

    public Boolean getVerified() {
        return verified;
    }

    public void setVerified(Boolean verified) {
        this.verified = verified;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }
}
