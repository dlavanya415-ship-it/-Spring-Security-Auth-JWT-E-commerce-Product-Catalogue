package com.example.catalogue;

import com.example.catalogue.config.CatalogueProperties;
import com.example.catalogue.security.JwtService;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceUnitTest {

    private static CatalogueProperties propsWith(String secret, String issuer, long ttlSeconds, long skewSeconds) {
        return new CatalogueProperties(
                new CatalogueProperties.SecurityProperties(
                        new CatalogueProperties.JwtProperties(secret, issuer, ttlSeconds, skewSeconds, 4096),
                        new CatalogueProperties.CorsProperties(List.of("http://localhost:3000")),
                        new CatalogueProperties.BootstrapUsersProperties("admin", "", "user", "")
                ),
                new CatalogueProperties.SeedProperties(false, 20000, 42L),
                new CatalogueProperties.QueryProperties(0, 25, 100, 10000, 80, 40, 2, new BigDecimal("1000000.00"), 16384),
                new CatalogueProperties.PerformanceProperties(
                        new CatalogueProperties.PerformanceProperties.Budgets(2500, 50, 75, 5, 300, 5)
                )
        );
    }

    private static String randomKey(int byteLength) {
        byte[] bytes = new byte[byteLength];
        for (int i = 0; i < byteLength; i++) {
            bytes[i] = (byte) ('A' + (i % 26));
        }
        return Base64.getEncoder().encodeToString(bytes);
    }

    @Test
    void rejectsBlankOrShortSecretAtStartup() {
        assertThrows(IllegalStateException.class, () -> new JwtService(propsWith("", "iss", 300, 10)));
        assertThrows(IllegalStateException.class, () -> new JwtService(propsWith("too-short-secret", "iss", 300, 10)));
    }

    @Test
    void roundTripsValidTokenAndRecordsNanoTiming() {
        JwtService svc = new JwtService(propsWith(randomKey(36), "catalogue-unit", 300, 10));
        JwtService.IssuedToken issued = svc.issueToken("alice", List.of("ROLE_USER", "ROLE_IGNORED"));
        JwtService.VerifiedToken verified = svc.verify(issued.value());

        assertEquals("alice", verified.user().username());
        assertEquals(List.of("ROLE_USER"), verified.user().roles());
        assertEquals("catalogue-unit", verified.issuer());
        assertTrue(verified.verifyDurationNanos() >= 0L);
    }

    @Test
    void rejectsWrongIssuerExpiredAndUnsignedTokens() {
        String key = randomKey(36);
        JwtService verifier = new JwtService(propsWith(key, "expected-iss", 300, 0));

        String wrongIssuerToken = new JwtService(propsWith(key, "other-iss", 300, 0))
                .issueToken("bob", List.of("ROLE_USER")).value();
        assertThrows(JwtException.class, () -> verifier.verify(wrongIssuerToken));

        String expired = Jwts.builder()
                .issuer("expected-iss")
                .subject("bob")
                .claim("roles", List.of("ROLE_USER"))
                .issuedAt(Date.from(Instant.now().minusSeconds(600)))
                .expiration(Date.from(Instant.now().minusSeconds(120)))
                .signWith(Keys.hmacShaKeyFor(key.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();
        assertThrows(JwtException.class, () -> verifier.verify(expired));

        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"admin\",\"iss\":\"expected-iss\",\"roles\":[\"ROLE_ADMIN\"]}".getBytes(StandardCharsets.UTF_8));
        assertThrows(JwtException.class, () -> verifier.verify(header + "." + payload + "."));
    }
}
