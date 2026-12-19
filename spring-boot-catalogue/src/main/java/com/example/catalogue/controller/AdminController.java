package com.example.catalogue.controller;

import com.example.catalogue.config.CatalogueProperties;
import com.example.catalogue.domain.TimingMetrics;
import com.example.catalogue.dto.ProductDtos.AdminStatsResponse;
import com.example.catalogue.dto.ProductDtos.SeedRequest;
import com.example.catalogue.service.ProductCatalogueService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final ProductCatalogueService catalogue;
    private final CatalogueProperties config;

    public AdminController(ProductCatalogueService catalogue, CatalogueProperties config) {
        this.catalogue = catalogue;
        this.config = config;
    }

    @GetMapping("/stats")
    public ResponseEntity<AdminStatsResponse> summary() {
        AdminStatsResponse data = catalogue.stats();
        return ResponseEntity.ok()
                .header("X-Execution-Time-Nanos", Long.toString(data.queryDurationNanos()))
                .body(data);
    }

    @PostMapping("/reseed")
    public ResponseEntity<Map<String, Object>> reseed(@Valid @RequestBody SeedRequest body) {
        long seed = body.randomSeed() != null ? body.randomSeed() : config.seed().randomSeed();
        TimingMetrics timing = catalogue.seed(body.count(), seed);
        return ResponseEntity.ok(Map.of(
                "seededCount", body.count(),
                "randomSeed", seed,
                "timings", timing
        ));
    }

    @DeleteMapping("/products")
    public ResponseEntity<Map<String, Integer>> purgeAll() {
        int cleared = catalogue.clear();
        return ResponseEntity.ok(Map.of("removed", cleared, "remaining", 0));
    }
}
