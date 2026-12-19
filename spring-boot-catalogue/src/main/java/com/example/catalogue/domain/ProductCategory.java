package com.example.catalogue.domain;

import java.util.Arrays;
import java.util.Optional;

public enum ProductCategory {
    ELECTRONICS,
    HOME,
    APPAREL,
    BOOKS,
    SPORTS,
    AUDIO,
    OFFICE,
    OUTDOOR;

    public static Optional<ProductCategory> fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toUpperCase();
        return Arrays.stream(values())
                .filter(c -> c.name().equals(normalized))
                .findFirst();
    }
}
