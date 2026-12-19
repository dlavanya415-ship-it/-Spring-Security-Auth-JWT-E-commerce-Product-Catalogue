package com.example.catalogue.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.List;

@Validated
@ConfigurationProperties(prefix = "catalogue")
public record CatalogueProperties(
        @Valid @NotNull SecurityProperties security,
        @Valid @NotNull SeedProperties seed,
        @Valid @NotNull QueryProperties query,
        @Valid @NotNull PerformanceProperties performance
) {
    public record SecurityProperties(
            @Valid @NotNull JwtProperties jwt,
            @Valid @NotNull CorsProperties cors,
            @Valid @NotNull BootstrapUsersProperties users
    ) {}

    public record JwtProperties(
            String secret,
            @NotBlank String issuer,
            @Positive @Max(86400) long ttlSeconds,
            @Min(0) @Max(300) long clockSkewSeconds,
            @Min(512) @Max(16384) int maxHeaderBytes
    ) {}

    public record CorsProperties(
            @NotEmpty List<@NotBlank String> allowedOrigins
    ) {}

    public record BootstrapUsersProperties(
            @NotBlank String adminUsername,
            String adminPasswordHash,
            @NotBlank String userUsername,
            String userPasswordHash
    ) {}

    public record SeedProperties(
            boolean enabled,
            @Min(0) @Max(250_000) int count,
            long randomSeed
    ) {}

    public record QueryProperties(
            @Min(0) int defaultPage,
            @Min(1) @Max(1000) int defaultSize,
            @Min(1) @Max(1000) int maxSize,
            @Min(0) @Max(1_000_000) int maxPage,
            @Min(1) @Max(500) int maxSearchLength,
            @Min(1) @Max(100) int maxCategoryLength,
            @Min(1) @Max(5) int maxSortFields,
            @NotNull @DecimalMin("1.00") BigDecimal maxPrice,
            @Min(1024) @Max(10_485_760) int maxRequestBodyBytes
    ) {}

    public record PerformanceProperties(
            @Valid @NotNull Budgets budgets
    ) {
        public record Budgets(
                @Positive long seedMs,
                @Positive long queryMs,
                @Positive long filterAndSortMs,
                @Positive long lookupMs,
                @Positive long authMs,
                @Positive long jwtVerifyMs
        ) {}
    }
}
