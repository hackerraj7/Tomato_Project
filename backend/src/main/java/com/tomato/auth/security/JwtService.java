package com.tomato.auth.security;

import com.tomato.auth.config.JwtProperties;
import com.tomato.auth.domain.User;
import com.tomato.auth.domain.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final int MIN_SECRET_BYTES = 32;

    private final JwtProperties properties;
    private final SecretKey signingKey;

    public JwtService(JwtProperties properties, Environment environment) {
        this.properties = properties;
        this.signingKey = resolveSigningKey(properties.secret(), environment);
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.accessTokenExpiration());

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
    }

    public Optional<JwtPrincipal> parseAndValidate(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(properties.issuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            UUID userId = UUID.fromString(claims.getSubject());
            String roleClaim = claims.get("role", String.class);
            UserRole role = UserRole.valueOf(roleClaim);
            String email = claims.get("email", String.class);

            return Optional.of(new JwtPrincipal(userId, email, role));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public long getAccessTokenExpirationSeconds() {
        return properties.accessTokenExpiration();
    }

    private SecretKey resolveSigningKey(String configuredSecret, Environment environment) {
        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");

        if (configuredSecret == null || configuredSecret.isBlank()) {
            if (isProd) {
                throw new IllegalStateException("JWT_SECRET must be configured in production.");
            }
            byte[] ephemeral = new byte[MIN_SECRET_BYTES];
            new SecureRandom().nextBytes(ephemeral);
            log.warn("JWT_SECRET is not set; generated an ephemeral in-memory signing key for non-production use. Tokens will invalidate on restart.");
            return Keys.hmacShaKeyFor(ephemeral);
        }

        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(configuredSecret);
            if (keyBytes.length < MIN_SECRET_BYTES) {
                keyBytes = configuredSecret.getBytes(StandardCharsets.UTF_8);
            }
        } catch (IllegalArgumentException ex) {
            keyBytes = configuredSecret.getBytes(StandardCharsets.UTF_8);
        }

        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET must provide at least 256 bits (32 bytes) of key material.");
        }

        return Keys.hmacShaKeyFor(keyBytes);
    }

    public record JwtPrincipal(UUID userId, String email, UserRole role) {
    }
}
