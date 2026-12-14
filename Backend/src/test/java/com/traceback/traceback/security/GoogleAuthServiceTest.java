package com.traceback.traceback.security;

import com.traceback.traceback.service.GoogleAuthService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GoogleAuthServiceTest {

    private static final String CLIENT_ID = "1234567890-test.apps.googleusercontent.com";

    @Test
    void parseAndValidateWithKey_acceptsValidToken_andRejectsInvalidClaims() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();

        GoogleAuthService service = new GoogleAuthService();
        Instant now = Instant.now();

        String validToken = Jwts.builder()
                .subject("google-sub-123")
                .issuer("https://accounts.google.com")
                .audience().add(CLIENT_ID).and()
                .claim("email", "Student.User@Campus.EDU")
                .claim("email_verified", true)
                .claim("name", "Campus Student")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(kp.getPrivate())
                .compact();

        GoogleAuthService.GoogleUserInfo info =
                service.parseAndValidateWithKey(validToken, kp.getPublic(), CLIENT_ID);
        assertThat(info.subject()).isEqualTo("google-sub-123");
        assertThat(info.email()).isEqualTo("student.user@campus.edu");
        assertThat(info.name()).isEqualTo("Campus Student");
        assertThat(info.emailVerified()).isTrue();

        String wrongAudience = Jwts.builder()
                .subject("google-sub-123")
                .issuer("https://accounts.google.com")
                .audience().add("wrong-client-id.apps.googleusercontent.com").and()
                .claim("email", "student@campus.edu")
                .claim("email_verified", true)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(kp.getPrivate())
                .compact();

        assertThatThrownBy(() -> service.parseAndValidateWithKey(wrongAudience, kp.getPublic(), CLIENT_ID))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("audience");

        String unverifiedEmail = Jwts.builder()
                .subject("google-sub-123")
                .issuer("https://accounts.google.com")
                .audience().add(CLIENT_ID).and()
                .claim("email", "student@campus.edu")
                .claim("email_verified", false)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(kp.getPrivate())
                .compact();

        assertThatThrownBy(() -> service.parseAndValidateWithKey(unverifiedEmail, kp.getPublic(), CLIENT_ID))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("verified");
    }
}
