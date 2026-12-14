package com.traceback.traceback.dto;

import java.time.LocalDateTime;

public class QrTokenResponse {

    private String requestId;
    private String qrPayload;
    private LocalDateTime expiresAt;
    private long ttlSeconds;

    public QrTokenResponse(
            String requestId,
            String qrPayload,
            LocalDateTime expiresAt,
            long ttlSeconds
    ) {
        this.requestId = requestId;
        this.qrPayload = qrPayload;
        this.expiresAt = expiresAt;
        this.ttlSeconds = ttlSeconds;
    }

    public String getRequestId() {
        return requestId;
    }

    public String getQrPayload() {
        return qrPayload;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public long getTtlSeconds() {
        return ttlSeconds;
    }
}
