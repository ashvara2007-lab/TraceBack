package com.traceback.traceback.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GoogleAuthService {

    private static final String GOOGLE_CERTS_URL = "https://www.googleapis.com/oauth2/v3/certs";
    private static final List<String> VALID_ISSUERS = List.of("https://accounts.google.com", "accounts.google.com");

    private final JsonParser jsonParser = JsonParserFactory.getJsonParser();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    private final Map<String, PublicKey> keyCache = new ConcurrentHashMap<>();
    private volatile Instant cacheExpiresAt = Instant.EPOCH;

    @Value("${app.google.client-id:}")
    private String googleClientId;

    public GoogleAuthService() {
    }

    public boolean isGoogleConfigured() {
        return googleClientId != null && !googleClientId.isBlank();
    }

    public String getGoogleClientId() {
        return isGoogleConfigured() ? googleClientId.trim() : null;
    }

    public GoogleUserInfo verifyIdToken(String idToken) {
        if (!isGoogleConfigured()) {
            throw new IllegalArgumentException("Google Sign-In is not configured on the server yet.");
        }
        if (idToken == null || idToken.isBlank()) {
            throw new BadCredentialsException("Missing Google identity token");
        }

        String[] parts = idToken.trim().split("\\.");
        if (parts.length != 3) {
            throw new BadCredentialsException("Invalid Google identity token format");
        }

        String keyId = extractKeyId(parts[0]);
        PublicKey signingKey = fetchPublicKey(keyId);
        return parseAndValidateWithKey(idToken.trim(), signingKey, googleClientId.trim());
    }

    public GoogleUserInfo parseAndValidateWithKey(String idToken, PublicKey signingKey, String expectedClientId) {
        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(idToken)
                    .getPayload();
        } catch (Exception ex) {
            throw new BadCredentialsException("Google identity token verification failed");
        }

        String issuer = claims.getIssuer();
        if (issuer == null || !VALID_ISSUERS.contains(issuer)) {
            throw new BadCredentialsException("Invalid Google token issuer");
        }

        if (!audienceMatches(claims.get("aud"), expectedClientId)) {
            throw new BadCredentialsException("Google token audience mismatch");
        }

        String subject = claims.getSubject();
        String email = claims.get("email", String.class);
        Boolean emailVerified = claims.get("email_verified", Boolean.class);
        String name = claims.get("name", String.class);

        if (subject == null || subject.isBlank() || email == null || email.isBlank()) {
            throw new BadCredentialsException("Google account profile information is incomplete");
        }
        if (!Boolean.TRUE.equals(emailVerified)) {
            throw new BadCredentialsException("Google account email must be verified");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String resolvedName = (name == null || name.isBlank())
                ? normalizedEmail.substring(0, normalizedEmail.indexOf('@'))
                : name.trim();

        return new GoogleUserInfo(subject.trim(), normalizedEmail, resolvedName, true);
    }

    private boolean audienceMatches(Object audClaim, String expectedClientId) {
        if (audClaim instanceof String audString) {
            return Objects.equals(expectedClientId, audString.trim());
        }
        if (audClaim instanceof Collection<?> audList) {
            return audList.stream().anyMatch(item -> Objects.equals(expectedClientId, String.valueOf(item).trim()));
        }
        return false;
    }

    private String extractKeyId(String headerSegment) {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(headerSegment);
            Map<String, Object> header = jsonParser.parseMap(new String(decoded, StandardCharsets.UTF_8));
            Object kidObj = header.get("kid");
            String kid = kidObj == null ? "" : String.valueOf(kidObj).trim();
            if (kid.isBlank()) {
                throw new BadCredentialsException("Google token header missing key ID");
            }
            return kid;
        } catch (BadCredentialsException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadCredentialsException("Invalid Google token header");
        }
    }

    protected PublicKey fetchPublicKey(String kid) {
        if (Instant.now().isBefore(cacheExpiresAt) && keyCache.containsKey(kid)) {
            return keyCache.get(kid);
        }
        refreshGoogleCerts();
        PublicKey key = keyCache.get(kid);
        if (key == null) {
            throw new BadCredentialsException("Google signing key not recognized");
        }
        return key;
    }

    private synchronized void refreshGoogleCerts() {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(GOOGLE_CERTS_URL))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                throw new IllegalStateException("Unable to fetch Google public keys");
            }

            Map<String, Object> root = jsonParser.parseMap(res.body());
            Object keysObj = root.get("keys");
            if (!(keysObj instanceof List<?> keys)) {
                throw new IllegalStateException("Unexpected Google JWKS payload");
            }

            keyCache.clear();
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            for (Object entry : keys) {
                if (!(entry instanceof Map<?, ?> jwk)) {
                    continue;
                }
                if (!"RSA".equals(String.valueOf(jwk.get("kty")))) {
                    continue;
                }
                String kid = jwk.get("kid") == null ? "" : String.valueOf(jwk.get("kid")).trim();
                String n = jwk.get("n") == null ? "" : String.valueOf(jwk.get("n")).trim();
                String e = jwk.get("e") == null ? "" : String.valueOf(jwk.get("e")).trim();
                if (kid.isBlank() || n.isBlank() || e.isBlank()) {
                    continue;
                }
                BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(n));
                BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(e));
                PublicKey pub = keyFactory.generatePublic(new RSAPublicKeySpec(modulus, exponent));
                keyCache.put(kid, pub);
            }
            cacheExpiresAt = Instant.now().plus(Duration.ofHours(6));
        } catch (BadCredentialsException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to verify Google authentication keys", ex);
        }
    }

    public record GoogleUserInfo(String subject, String email, String name, boolean emailVerified) {
    }
}
