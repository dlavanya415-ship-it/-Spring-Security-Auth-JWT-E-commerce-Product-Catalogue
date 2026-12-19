package com.example.catalogue.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record Product(
        long id,
        String sku,
        String name,
        ProductCategory category,
        String brand,
        String description,
        BigDecimal price,
        int stock,
        double rating,
        boolean active,
        Instant createdAt
) {}
