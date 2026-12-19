package com.example.catalogue.security;

import com.example.catalogue.config.CatalogueProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;
    private static final Set<String> ALLOWED_ROLES = Set.of("ROLE_USER", "ROLE_ADMIN");

    private final SecretKey signingKey;
    private final String issuer;
    private final long ttlSeconds;
    private final long clockSkewSeconds;

    public JwtService(CatalogueProperties properties) {
        CatalogueProperties.JwtProperties jwtProps = properties.security().jwt();
        String secret = jwtProps.secret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT signing secret is required. Set JWT_SECRET env var (minimum 32 bytes / 256 bits)."
            );
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT signing secret must be at least 32 bytes (256 bits) for HS256; received " + keyBytes.length + " bytes."
            );
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.issuer = jwtProps.issuer();
        this.ttlSeconds = jwtProps.ttlSeconds();
        this.clockSkewSeconds = jwtProps.clockSkewSeconds();
    }

    public IssuedToken issueToken(String username, List<String> roles) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ttlSeconds);

        List<String> sanitizedRoles = roles.stream()
                .filter(ALLOWED_ROLES::contains)
                .distinct()
                .toList();

        String token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(username)
                .claim("roles", sanitizedRoles)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();

        return new IssuedToken(token, expiresAt, ttlSeconds, issuer, sanitizedRoles);
    }

    public VerifiedToken verify(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new JwtException("Missing token");
        }
        long startNanos = System.nanoTime();
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(issuer)
                .clockSkewSeconds(clockSkewSeconds)
                .build()
                .parseSignedClaims(rawToken)
                .getPayload();

        String subject = claims.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new JwtException("Missing subject claim");
        }

        Object rawRoles = claims.get("roles");
        List<String> roles = new ArrayList<>();
        if (rawRoles instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof String role && ALLOWED_ROLES.contains(role)) {
                    roles.add(role);
                }
            }
        }
        if (roles.isEmpty()) {
            throw new JwtException("Token contains no valid roles");
        }

        long durationNanos = System.nanoTime() - startNanos;
        return new VerifiedToken(new AuthUser(subject, List.copyOf(roles)), claims.getIssuer(), durationNanos);
    }

    public record IssuedToken(
            String value,
            Instant expiresAt,
            long ttlSeconds,
            String issuer,
            List<String> roles
    ) {}

    public record VerifiedToken(
            AuthUser user,
            String issuer,
            long verifyDurationNanos
    ) {}
}
