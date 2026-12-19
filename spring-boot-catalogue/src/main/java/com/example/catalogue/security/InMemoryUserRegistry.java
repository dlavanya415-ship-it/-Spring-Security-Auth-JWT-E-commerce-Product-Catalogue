package com.example.catalogue.security;

import com.example.catalogue.config.CatalogueProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory user registry backed exclusively by externalized BCrypt hashes.
 * Fails closed when hashes are unset (no hardcoded plaintext production passwords).
 */
@Component
public class InMemoryUserRegistry {

    private static final Logger log = LoggerFactory.getLogger(InMemoryUserRegistry.class);

    private final Map<String, StoredUser> users = new ConcurrentHashMap<>();
    private final PasswordEncoder passwordEncoder;

    public InMemoryUserRegistry(CatalogueProperties properties, PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        CatalogueProperties.BootstrapUsersProperties cfg = properties.security().users();

        registerIfConfigured(cfg.adminUsername(), cfg.adminPasswordHash(), List.of("ROLE_ADMIN", "ROLE_USER"));
        registerIfConfigured(cfg.userUsername(), cfg.userPasswordHash(), List.of("ROLE_USER"));

        if (users.isEmpty()) {
            log.warn("No bootstrap user password hashes configured. Set APP_ADMIN_PASSWORD_HASH / APP_USER_PASSWORD_HASH to enable /api/v1/auth/login.");
        }
    }

    private void registerIfConfigured(String username, String bcryptHash, List<String> roles) {
        if (username == null || username.isBlank() || bcryptHash == null || bcryptHash.isBlank()) {
            return;
        }
        if (!bcryptHash.startsWith("$2a$") && !bcryptHash.startsWith("$2b$") && !bcryptHash.startsWith("$2y$")) {
            throw new IllegalStateException("Password hash for user '" + username + "' must be a valid BCrypt hash.");
        }
        users.put(username.trim().toLowerCase(), new StoredUser(username.trim(), bcryptHash.trim(), List.copyOf(roles)));
    }

    public Optional<AuthUser> authenticate(String username, String rawPassword) {
        if (username == null || rawPassword == null) {
            return Optional.empty();
        }
        StoredUser stored = users.get(username.trim().toLowerCase());
        if (stored == null) {
            // Perform a dummy BCrypt check to minimize username-enumeration timing differences.
            passwordEncoder.matches(rawPassword, DUMMY_HASH);
            return Optional.empty();
        }
        if (!passwordEncoder.matches(rawPassword, stored.passwordHash())) {
            return Optional.empty();
        }
        return Optional.of(new AuthUser(stored.username(), stored.roles()));
    }

    private static final String DUMMY_HASH = "$2a$10$7EqJtq98hPqEX7fNZaFWoOHi7H6I6L6Z4S9G9k9q2pK5q3w6eR8jS";

    private record StoredUser(String username, String passwordHash, List<String> roles) {}
}
