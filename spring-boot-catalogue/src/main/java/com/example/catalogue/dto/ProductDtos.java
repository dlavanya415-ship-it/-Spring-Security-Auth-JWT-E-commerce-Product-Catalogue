package com.example.catalogue.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Map;

public final class ProductDtos {
    private ProductDtos() {}

    public record CreateProductRequest(
            @NotBlank(message = "SKU is required")
            @Pattern(regexp = "^[A-Z0-9-]{4,32}$", message = "SKU must be 4-32 uppercase alphanumeric or hyphen characters")
            String sku,

            @NotBlank(message = "Name is required")
            @Size(min = 2, max = 120, message = "Name must be between 2 and 120 characters")
            String name,

            @NotBlank(message = "Category is required")
            @Size(max = 40, message = "Category exceeds maximum length")
            String category,

            @NotBlank(message = "Brand is required")
            @Size(min = 2, max = 60, message = "Brand must be between 2 and 60 characters")
            String brand,

            @Size(max = 500, message = "Description must be at most 500 characters")
            String description,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be positive")
            @DecimalMax(value = "1000000.00", message = "Price exceeds configured ceiling")
            BigDecimal price,

            @Min(value = 0, message = "Stock cannot be negative")
            @Max(value = 1_000_000, message = "Stock exceeds maximum bound")
            int stock,

            @DecimalMin(value = "0.0", message = "Rating must be between 0.0 and 5.0")
            @DecimalMax(value = "5.0", message = "Rating must be between 0.0 and 5.0")
            double rating,

            Boolean active
    ) {}

    public record UpdateProductRequest(
            @NotBlank(message = "Name is required")
            @Size(min = 2, max = 120, message = "Name must be between 2 and 120 characters")
            String name,

            @NotBlank(message = "Category is required")
            @Size(max = 40, message = "Category exceeds maximum length")
            String category,

            @NotBlank(message = "Brand is required")
            @Size(min = 2, max = 60, message = "Brand must be between 2 and 60 characters")
            String brand,

            @Size(max = 500, message = "Description must be at most 500 characters")
            String description,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be positive")
            @DecimalMax(value = "1000000.00", message = "Price exceeds configured ceiling")
            BigDecimal price,

            @Min(value = 0, message = "Stock cannot be negative")
            @Max(value = 1_000_000, message = "Stock exceeds maximum bound")
            int stock,

            @DecimalMin(value = "0.0", message = "Rating must be between 0.0 and 5.0")
            @DecimalMax(value = "5.0", message = "Rating must be between 0.0 and 5.0")
            double rating,

            @NotNull(message = "Active flag is required")
            Boolean active
    ) {}

    public record SeedRequest(
            @Min(value = 0, message = "Seed count cannot be negative")
            @Max(value = 250_000, message = "Seed count exceeds safety limit")
            int count,
            Long randomSeed
    ) {}

    public record AdminStatsResponse(
            int totalProducts,
            long activeProducts,
            long inStockProducts,
            Map<String, Long> categoryCounts,
            long lastSeedDurationNanos,
            double lastSeedDurationMs,
            long seedBudgetMs,
            boolean seedWithinBudget,
            long queryDurationNanos
    ) {}
}
