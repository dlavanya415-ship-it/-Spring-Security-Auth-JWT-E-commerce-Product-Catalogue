package com.example.catalogue.controller;

import com.example.catalogue.domain.PageResult;
import com.example.catalogue.domain.Product;
import com.example.catalogue.domain.ProductQuery;
import com.example.catalogue.domain.TimingMetrics;
import com.example.catalogue.dto.ProductDtos.CreateProductRequest;
import com.example.catalogue.dto.ProductDtos.UpdateProductRequest;
import com.example.catalogue.security.JwtAuthenticationFilter;
import com.example.catalogue.service.ProductCatalogueService;
import com.example.catalogue.service.ProductValidationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;

@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

    private final ProductCatalogueService catalogue;
    private final ProductValidationService validator;

    public ProductController(ProductCatalogueService catalogue, ProductValidationService validator) {
        this.catalogue = catalogue;
        this.validator = validator;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public ResponseEntity<PageResult<Product>> search(
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "minPrice", required = false) BigDecimal minPrice,
            @RequestParam(name = "maxPrice", required = false) BigDecimal maxPrice,
            @RequestParam(name = "minRating", required = false) Double minRating,
            @RequestParam(name = "inStock", required = false) Boolean inStock,
            @RequestParam(name = "activeOnly", required = false) Boolean activeOnly,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", required = false) Integer size,
            HttpServletRequest req
    ) {
        ProductQuery criteria = validator.validateAndBuildQuery(
                q, category, minPrice, maxPrice, minRating, inStock, activeOnly, sort, page, size
        );
        Long jwtNs = (Long) req.getAttribute(JwtAuthenticationFilter.ATTR_JWT_VERIFY_NANOS);
        PageResult<Product> out = catalogue.query(criteria, jwtNs);
        TimingMetrics t = out.timings();

        return ResponseEntity.ok()
                .header("X-Execution-Time-Nanos", Long.toString(t.operationNanos()))
                .header("X-Budget-Status", t.withinBudget() ? "WITHIN_BUDGET" : "OVER_BUDGET")
                .body(out);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public ResponseEntity<Product> fetchOne(@PathVariable("id") long id, HttpServletRequest req) {
        Long jwtNs = (Long) req.getAttribute(JwtAuthenticationFilter.ATTR_JWT_VERIFY_NANOS);
        ProductCatalogueService.ProductResult found = catalogue.getById(id, jwtNs);
        TimingMetrics t = found.timings();

        return ResponseEntity.ok()
                .header("X-Execution-Time-Nanos", Long.toString(t.operationNanos()))
                .header("X-Budget-Status", t.withinBudget() ? "WITHIN_BUDGET" : "OVER_BUDGET")
                .body(found.product());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Product> add(@Valid @RequestBody CreateProductRequest payload) {
        Product saved = catalogue.create(payload);
        return ResponseEntity
                .created(URI.create("/api/v1/products/" + saved.id()))
                .body(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Product> replace(
            @PathVariable("id") long id,
            @Valid @RequestBody UpdateProductRequest payload
    ) {
        return ResponseEntity.ok(catalogue.update(id, payload));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> remove(@PathVariable("id") long id) {
        catalogue.delete(id);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
