package com.traceback.traceback.security;

import com.traceback.traceback.exception.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-memory sliding-window login brute-force and credential-stuffing rate limiter.
 * Tracks failures per (clientIp, identifier), per normalized identifier, and per clientIp.
 */
@Component
public class LoginRateLimiter {

    private static final int MAX_TRACKED_KEYS = 5000;

    private final int maxAttemptsPerPair;
    private final int maxAttemptsPerIdentifier;
    private final int maxAttemptsPerIp;
    private final Duration window;

    private final Map<String, AttemptBucket> attempts = new ConcurrentHashMap<>();

    @Autowired
    public LoginRateLimiter(
            @Value("${app.security.login-rate-limit.max-attempts:5}") int maxAttemptsPerPair,
            @Value("${app.security.login-rate-limit.identifier-max-attempts:10}") int maxAttemptsPerIdentifier,
            @Value("${app.security.login-rate-limit.ip-max-attempts:25}") int maxAttemptsPerIp,
            @Value("${app.security.login-rate-limit.window-minutes:15}") long windowMinutes
    ) {
        this.maxAttemptsPerPair = Math.max(1, maxAttemptsPerPair);
        this.maxAttemptsPerIdentifier = Math.max(1, maxAttemptsPerIdentifier);
        this.maxAttemptsPerIp = Math.max(1, maxAttemptsPerIp);
        this.window = Duration.ofMinutes(Math.max(1L, windowMinutes));
    }

    public LoginRateLimiter() {
        this(5, 10, 25, 15);
    }

    public void checkAllowed(String clientIp, String identifier) {
        Instant now = Instant.now();
        String ip = normalizeIp(clientIp);
        String id = normalizeIdentifier(identifier);

        if (isBlocked("pair:" + ip + "|" + id, maxAttemptsPerPair, now)
                || (!id.isEmpty() && isBlocked("id:" + id, maxAttemptsPerIdentifier, now))
                || isBlocked("ip:" + ip, maxAttemptsPerIp, now)) {
            throw new TooManyRequestsException("Too many failed login attempts. Please try again later.");
        }
    }

    public void checkIpAllowed(String clientIp) {
        Instant now = Instant.now();
        String ip = normalizeIp(clientIp);
        if (isBlocked("ip:" + ip, maxAttemptsPerIp, now)) {
            throw new TooManyRequestsException("Too many authentication attempts from this network. Please try again later.");
        }
    }

    public void recordFailure(String clientIp, String identifier) {
        Instant now = Instant.now();
        evictExpiredIfNeeded(now);
        String ip = normalizeIp(clientIp);
        String id = normalizeIdentifier(identifier);

        increment("pair:" + ip + "|" + id, now);
        if (!id.isEmpty()) {
            increment("id:" + id, now);
        }
        increment("ip:" + ip, now);
    }

    public void recordIpFailure(String clientIp) {
        Instant now = Instant.now();
        evictExpiredIfNeeded(now);
        increment("ip:" + normalizeIp(clientIp), now);
    }

    public void resetFailures(String clientIp, String identifier) {
        String ip = normalizeIp(clientIp);
        String id = normalizeIdentifier(identifier);
        attempts.remove("pair:" + ip + "|" + id);
        if (!id.isEmpty()) {
            attempts.remove("id:" + id);
        }
    }

    private boolean isBlocked(String key, int limit, Instant now) {
        AttemptBucket bucket = attempts.get(key);
        if (bucket == null) {
            return false;
        }
        if (!now.isBefore(bucket.expiresAt)) {
            attempts.remove(key, bucket);
            return false;
        }
        return bucket.count.get() >= limit;
    }

    private void increment(String key, Instant now) {
        attempts.compute(key, (k, existing) -> {
            if (existing == null || !now.isBefore(existing.expiresAt)) {
                return new AttemptBucket(new AtomicInteger(1), now.plus(window));
            }
            existing.count.incrementAndGet();
            return existing;
        });
    }

    private void evictExpiredIfNeeded(Instant now) {
        if (attempts.size() < MAX_TRACKED_KEYS) {
            return;
        }
        attempts.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expiresAt));
    }

    private String normalizeIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "unknown";
        }
        return clientIp.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return "";
        }
        return identifier.trim().toLowerCase(Locale.ROOT);
    }

    private record AttemptBucket(AtomicInteger count, Instant expiresAt) {
    }
}
