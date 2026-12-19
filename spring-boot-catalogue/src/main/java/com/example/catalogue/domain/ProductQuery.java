package com.example.catalogue.domain;

import java.math.BigDecimal;
import java.util.List;

public record ProductQuery(
        String search,
        ProductCategory category,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        Double minRating,
        Boolean inStockOnly,
        Boolean activeOnly,
        List<SortSpec> sortSpecs,
        int page,
        int size
) {
    public record SortSpec(String field, boolean ascending) {}
}
