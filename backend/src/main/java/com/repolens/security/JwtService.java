package com.repolens.security;

import com.repolens.config.AppProperties;
import com.repolens.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    public static final String SESSION_COOKIE_NAME = "REPOLENS_TOKEN";
    public static final String OAUTH_STATE_COOKIE_NAME = "REPOLENS_OAUTH_STATE";
    private static final long SESSION_TTL_SECONDS = 7L * 24 * 60 * 60;
    private static final long OAUTH_STATE_TTL_SECONDS = 600L;

    private final SecretKey signingKey;

    public JwtService(AppProperties appProperties) {
        try {
            String rawSecret = appProperties.getJwtSecret();
            if (rawSecret == null || rawSecret.isBlank()) {
                throw new IllegalStateException("APP_JWT_SECRET must not be blank");
            }
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha256.digest(rawSecret.getBytes(StandardCharsets.UTF_8));
            this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize JWT signing key", ex);
        }
    }

    public String createSessionToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("username", user.getUsername())
                .claim("role", user.getRole())
                .claim("demo", user.isDemo())
                .claim("typ", "session")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(SESSION_TTL_SECONDS)))
                .signWith(signingKey)
                .compact();
    }

    public Optional<Long> parseUserIdFromSessionToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            if (!"session".equals(claims.get("typ", String.class))) {
                return Optional.empty();
            }
            return Optional.of(Long.parseLong(claims.getSubject()));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public String createOAuthStateToken() {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("typ", "oauth_state")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(OAUTH_STATE_TTL_SECONDS)))
                .signWith(signingKey)
                .compact();
    }

    public boolean validateOAuthStateToken(String stateParam, String stateCookie) {
        if (stateParam == null || stateParam.isBlank() || stateCookie == null || stateCookie.isBlank()) {
            return false;
        }
        if (!MessageDigest.isEqual(
                stateParam.getBytes(StandardCharsets.UTF_8),
                stateCookie.getBytes(StandardCharsets.UTF_8))) {
            return false;
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(stateParam)
                    .getPayload();
            return "oauth_state".equals(claims.get("typ", String.class));
        } catch (Exception ex) {
            return false;
        }
    }
}
