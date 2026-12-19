package com.example.catalogue.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(
            @NotBlank(message = "Username is required")
            @Size(min = 3, max = 64, message = "Username must be between 3 and 64 characters")
            String username,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 128, message = "Password must be between 6 and 128 characters")
            String password
    ) {}

    public record TokenResponse(
            String accessToken,
            String tokenType,
            long expiresInSeconds,
            Instant expiresAt,
            String issuer,
            String username,
            List<String> roles,
            long authDurationNanos
    ) {}

    public record UserProfileResponse(
            String username,
            List<String> roles,
            String issuer,
            Long jwtVerifyNanos
    ) {}
}
