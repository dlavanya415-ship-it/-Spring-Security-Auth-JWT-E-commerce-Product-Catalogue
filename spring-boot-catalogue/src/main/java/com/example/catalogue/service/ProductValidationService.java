package com.example.catalogue.service;

import com.example.catalogue.config.CatalogueProperties;
import com.example.catalogue.domain.ProductCategory;
import com.example.catalogue.domain.ProductQuery;
import com.example.catalogue.exception.ApiException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ProductValidationService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "name", "price", "rating", "stock", "createdAt"
    );

    private final CatalogueProperties.QueryProperties limits;

    public ProductValidationService(CatalogueProperties properties) {
        this.limits = properties.query();
    }

    public ProductQuery validateAndBuildQuery(
            String rawSearch,
            String rawCategory,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Double minRating,
            Boolean inStockOnly,
            Boolean activeOnly,
            String rawSort,
            Integer page,
            Integer size
    ) {
        Map<String, String> errors = new LinkedHashMap<>();

        String search = null;
        if (rawSearch != null) {
            String trimmed = rawSearch.trim();
            if (trimmed.length() > limits.maxSearchLength()) {
                errors.put("q", "Search query must be at most " + limits.maxSearchLength() + " characters");
            } else if (containsControlChars(trimmed)) {
                errors.put("q", "Search query must not contain control characters");
            } else if (!trimmed.isEmpty()) {
                search = trimmed.toLowerCase();
            }
        }

        ProductCategory category = null;
        if (rawCategory != null && !rawCategory.isBlank()) {
            if (rawCategory.length() > limits.maxCategoryLength()) {
                errors.put("category", "Category exceeds maximum length of " + limits.maxCategoryLength());
            } else {
                category = ProductCategory.fromString(rawCategory).orElse(null);
                if (category == null) {
                    errors.put("category", "Unsupported category. Allowed: ELECTRONICS, HOME, APPAREL, BOOKS, SPORTS, AUDIO, OFFICE, OUTDOOR");
                }
            }
        }

        if (minPrice != null) {
            if (minPrice.compareTo(BigDecimal.ZERO) < 0) {
                errors.put("minPrice", "minPrice cannot be negative");
            } else if (minPrice.compareTo(limits.maxPrice()) > 0) {
                errors.put("minPrice", "minPrice exceeds ceiling of " + limits.maxPrice());
            }
        }

        if (maxPrice != null) {
            if (maxPrice.compareTo(BigDecimal.ZERO) < 0) {
                errors.put("maxPrice", "maxPrice cannot be negative");
            } else if (maxPrice.compareTo(limits.maxPrice()) > 0) {
                errors.put("maxPrice", "maxPrice exceeds ceiling of " + limits.maxPrice());
            }
        }

        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            errors.put("priceRange", "minPrice cannot be greater than maxPrice");
        }

        if (minRating != null) {
            if (minRating.isNaN() || minRating.isInfinite() || minRating < 0.0 || minRating > 5.0) {
                errors.put("minRating", "minRating must be a finite number between 0.0 and 5.0");
            }
        }

        int resolvedPage = page != null ? page : limits.defaultPage();
        if (resolvedPage < 0) {
            errors.put("page", "page must be >= 0");
        } else if (resolvedPage > limits.maxPage()) {
            errors.put("page", "page must be <= " + limits.maxPage());
        }

        int resolvedSize = size != null ? size : limits.defaultSize();
        if (resolvedSize < 1) {
            errors.put("size", "size must be >= 1");
        } else if (resolvedSize > limits.maxSize()) {
            errors.put("size", "size must be <= " + limits.maxSize());
        }

        List<ProductQuery.SortSpec> sortSpecs = parseSort(rawSort, errors);

        if (!errors.isEmpty()) {
            throw ApiException.badRequest("Query parameters failed upfront validation", errors);
        }

        return new ProductQuery(
                search,
                category,
                minPrice,
                maxPrice,
                minRating,
                Boolean.TRUE.equals(inStockOnly),
                activeOnly != null ? activeOnly : Boolean.TRUE,
                sortSpecs,
                resolvedPage,
                resolvedSize
        );
    }

    public ProductCategory validateCategoryOrThrow(String rawCategory) {
        if (rawCategory == null || rawCategory.isBlank() || rawCategory.length() > limits.maxCategoryLength()) {
            throw ApiException.badRequest("Invalid category", Map.of("category", "Unsupported or oversized category"));
        }
        return ProductCategory.fromString(rawCategory)
                .orElseThrow(() -> ApiException.badRequest("Invalid category",
                        Map.of("category", "Allowed: ELECTRONICS, HOME, APPAREL, BOOKS, SPORTS, AUDIO, OFFICE, OUTDOOR")));
    }

    private List<ProductQuery.SortSpec> parseSort(String rawSort, Map<String, String> errors) {
        if (rawSort == null || rawSort.isBlank()) {
            return List.of(new ProductQuery.SortSpec("id", true));
        }
        if (rawSort.length() > 64) {
            errors.put("sort", "Sort expression exceeds maximum length");
            return List.of();
        }

        String[] clauses = rawSort.split(";");
        if (clauses.length > limits.maxSortFields()) {
            errors.put("sort", "At most " + limits.maxSortFields() + " sort fields are permitted");
            return List.of();
        }

        List<ProductQuery.SortSpec> result = new ArrayList<>(clauses.length);
        for (String clause : clauses) {
            String[] parts = clause.trim().split(",");
            String field = parts[0].trim();
            if (!ALLOWED_SORT_FIELDS.contains(field)) {
                errors.put("sort", "Unsupported sort field '" + field + "'. Allowed: id, name, price, rating, stock, createdAt");
                return List.of();
            }
            boolean ascending = true;
            if (parts.length > 2) {
                errors.put("sort", "Sort clause must use format 'field,asc' or 'field,desc'");
                return List.of();
            } else if (parts.length == 2) {
                String dir = parts[1].trim().toLowerCase();
                if ("desc".equals(dir)) {
                    ascending = false;
                } else if (!"asc".equals(dir)) {
                    errors.put("sort", "Sort direction must be 'asc' or 'desc'");
                    return List.of();
                }
            }
            result.add(new ProductQuery.SortSpec(field, ascending));
        }
        return result;
    }

    private boolean containsControlChars(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch < 0x20 || ch == 0x7F) {
                return true;
            }
        }
        return false;
    }
}
