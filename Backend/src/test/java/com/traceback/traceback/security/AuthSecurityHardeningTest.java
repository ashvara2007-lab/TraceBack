package com.traceback.traceback.security;

import com.traceback.traceback.dto.ChangePasswordRequest;
import com.traceback.traceback.exception.TooManyRequestsException;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.NotificationRepository;
import com.traceback.traceback.repository.UserRepository;
import com.traceback.traceback.service.GoogleAuthService;
import com.traceback.traceback.service.ImageService;
import com.traceback.traceback.service.MatchingService;
import com.traceback.traceback.service.PointsService;
import com.traceback.traceback.service.UserProfileService;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthSecurityHardeningTest {

    @Test
    void loginRateLimiter_blocksExcessiveFailuresByPairAndIdentifierAndResetsOnSuccess() {
        LoginRateLimiter limiter = new LoginRateLimiter(3, 5, 10, 15);

        limiter.recordFailure("10.0.0.1", "student@campus.edu");
        limiter.recordFailure("10.0.0.1", "student@campus.edu");
        limiter.checkAllowed("10.0.0.1", "student@campus.edu");

        limiter.recordFailure("10.0.0.1", "student@campus.edu");
        assertThatThrownBy(() -> limiter.checkAllowed("10.0.0.1", "student@campus.edu"))
                .isInstanceOf(TooManyRequestsException.class);

        // Rotating spoofed X-Forwarded-For headers still hits identifier limit (5)
        limiter.recordFailure("10.0.0.2", "student@campus.edu");
        limiter.recordFailure("10.0.0.3", "student@campus.edu");
        assertThatThrownBy(() -> limiter.checkAllowed("10.0.0.4", "student@campus.edu"))
                .isInstanceOf(TooManyRequestsException.class);

        limiter.resetFailures("10.0.0.1", "student@campus.edu");
        limiter.checkAllowed("10.0.0.1", "student@campus.edu");
    }

    @Test
    void jwtInvalidatedImmediatelyAfterPasswordChangeWhileNewTokenWorks() throws Exception {
        SecurityContextHolder.clearContext();

        JwtService jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secret", "test-only-hmac-secret-key-at-least-32-bytes-long");
        ReflectionTestUtils.setField(jwtService, "expiration", 3600_000L);

        UserRepository userRepo = mock(UserRepository.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        User user = new User("Student", "student@campus.edu", encoder.encode("OldPass@123"));
        user.setId("u-1");
        user.setTokenVersion(0L);

        when(userRepo.findByEmail("student@campus.edu")).thenReturn(Optional.of(user));
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        @SuppressWarnings("unchecked")
        ObjectProvider<JwtService> jwtProvider = mock(ObjectProvider.class);
        when(jwtProvider.getIfAvailable()).thenReturn(jwtService);

        UserProfileService profileService = new UserProfileService(
                userRepo,
                mock(ItemRequestRepository.class),
                mock(LostReportRepository.class),
                mock(FoundItemRepository.class),
                mock(NotificationRepository.class),
                encoder,
                mock(ImageService.class),
                mock(MatchingService.class),
                mock(PointsService.class),
                jwtProvider,
                "CSE",
                "Third Year"
        );

        String oldToken = jwtService.generateToken("student@campus.edu", user.getTokenVersion());
        ChangePasswordRequest req = new ChangePasswordRequest();
        req.setCurrentPassword("OldPass@123");
        req.setNewPassword("NewPass@123");
        req.setConfirmPassword("NewPass@123");

        String newToken = profileService.changePasswordAndIssueToken(req, "student@campus.edu");
        assertThat(user.getTokenVersion()).isEqualTo(1L);
        assertThat(newToken).isNotBlank();

        CustomUserDetailsService uds = new CustomUserDetailsService(userRepo);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, uds);
        FilterChain chain = mock(FilterChain.class);

        // Old token MUST NOT authenticate after password change
        MockHttpServletRequest oldReq = new MockHttpServletRequest();
        oldReq.addHeader("Authorization", "Bearer " + oldToken);
        filter.doFilter(oldReq, new MockHttpServletResponse(), chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // New rotated token authenticates cleanly
        MockHttpServletRequest newReq = new MockHttpServletRequest();
        newReq.addHeader("Authorization", "Bearer " + newToken);
        filter.doFilter(newReq, new MockHttpServletResponse(), chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo("student@campus.edu");
        SecurityContextHolder.clearContext();
    }

    @Test
    void googleJwksCache_preventsUnknownKidRefreshStormAndPreservesValidKeysOnRefreshError() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        RSAPublicKey rsaPub = (RSAPublicKey) kp.getPublic();

        String validKid = "kid-valid-1";
        String validJwksJson = """
                {
                  "keys": [
                    {
                      "kty": "RSA",
                      "kid": "%s",
                      "n": "%s",
                      "e": "%s"
                    }
                  ]
                }
                """.formatted(
                validKid,
                Base64.getUrlEncoder().withoutPadding().encodeToString(rsaPub.getModulus().toByteArray()),
                Base64.getUrlEncoder().withoutPadding().encodeToString(rsaPub.getPublicExponent().toByteArray())
        );

        AtomicInteger fetchCount = new AtomicInteger(0);
        AtomicInteger failRefreshes = new AtomicInteger(0);
        Instant baseTime = Instant.parse("2026-12-16T10:00:00Z");
        Instant[] currentTime = new Instant[]{baseTime};

        Clock mutableClock = new Clock() {
            @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return currentTime[0]; }
        };

        GoogleAuthService googleService = new GoogleAuthService(mutableClock, Duration.ofSeconds(60)) {
            @Override
            protected JwksFetchResult fetchGoogleJwksPayload() {
                fetchCount.incrementAndGet();
                if (failRefreshes.get() > 0) {
                    throw new IllegalStateException("Transient Google outage");
                }
                return new JwksFetchResult(validJwksJson, "public, max-age=300");
            }
        };
        ReflectionTestUtils.setField(googleService, "googleClientId", "test-client-id.apps.googleusercontent.com");

        String validJwt = Jwts.builder()
                .header().add("kid", validKid).and()
                .issuer("https://accounts.google.com")
                .audience().add("test-client-id.apps.googleusercontent.com").and()
                .subject("sub-123")
                .claim("email", "user@campus.edu")
                .claim("email_verified", true)
                .expiration(Date.from(baseTime.plusSeconds(3600)))
                .signWith(kp.getPrivate())
                .compact();

        // First call populates cache (1 fetch)
        assertThat(googleService.verifyIdToken(validJwt).email()).isEqualTo("user@campus.edu");
        assertThat(fetchCount.get()).isEqualTo(1);

        // 15 attacker tokens with unknown kid within cooldown MUST NOT trigger 15 refreshes
        for (int i = 0; i < 15; i++) {
            String evilJwt = Jwts.builder()
                    .header().add("kid", "unknown-evil-" + i).and()
                    .subject("evil")
                    .signWith(kp.getPrivate())
                    .compact();
            assertThatThrownBy(() -> googleService.verifyIdToken(evilJwt))
                    .isInstanceOf(BadCredentialsException.class);
        }
        assertThat(fetchCount.get()).isEqualTo(1);

        // Even after TTL expires, a failed refresh preserves previously cached valid key within grace window
        currentTime[0] = baseTime.plusSeconds(305);
        failRefreshes.set(1);
        assertThat(googleService.verifyIdToken(validJwt).email()).isEqualTo("user@campus.edu");
    }
}
