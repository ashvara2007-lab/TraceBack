package com.traceback.traceback.dto;

import jakarta.validation.constraints.NotBlank;

public class QrVerifyRequest {

    private String requestId;

    @NotBlank(message = "QR payload is required")
    private String qrPayload;

    public QrVerifyRequest() {
    }

    public String getRequestId() {
        return requestId;
    }

    public String getQrPayload() {
        return qrPayload;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public void setQrPayload(String qrPayload) {
        this.qrPayload = qrPayload;
    }
}
