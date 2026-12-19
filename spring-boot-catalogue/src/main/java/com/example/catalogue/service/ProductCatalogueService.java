package com.example.catalogue.service;

import com.example.catalogue.config.CatalogueProperties;
import com.example.catalogue.domain.PageResult;
import com.example.catalogue.domain.Product;
import com.example.catalogue.domain.ProductCategory;
import com.example.catalogue.domain.ProductQuery;
import com.example.catalogue.domain.TimingMetrics;
import com.example.catalogue.dto.ProductDtos;
import com.example.catalogue.exception.ApiException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Service
public class ProductCatalogueService {

    private static final String[] BRANDS = {
            "NordicCraft", "Kestrel", "Bramwell", "Alderwood", "VeronaLabs",
            "CobaltWorks", "Halcyon", "Solstice", "Mariner", "Quarry"
    };

    private static final Map<ProductCategory, String[]> NOUNS = Map.of(
            ProductCategory.ELECTRONICS, new String[]{"USB-C Dock", "Mechanical Keyboard", "4K Monitor", "NVMe Enclosure", "Power Bank", "Smart Hub"},
            ProductCategory.HOME, new String[]{"Desk Lamp", "Ceramic Kettle", "Wool Throw", "Air Purifier", "Espresso Scale", "Storage Tray"},
            ProductCategory.APPAREL, new String[]{"Merino Crew", "Canvas Jacket", "Linen Shirt", "Trail Fleece", "Tech Chino", "Rain Shell"},
            ProductCategory.BOOKS, new String[]{"Systems Design", "Distributed SQL", "Security Patterns", "Concurrency Guide", "API Architecture", "Field Manual"},
            ProductCategory.SPORTS, new String[]{"Carbon Racket", "Grip Tape", "Balance Board", "Resistance Set", "Training Mat", "Hydration Vest"},
            ProductCategory.AUDIO, new String[]{"Studio Monitors", "DAC Amplifier", "Open-Back Cans", "USB Microphone", "Acoustic Panel", "Field Recorder"},
            ProductCategory.OFFICE, new String[]{"Task Chair", "Monitor Arm", "Drafting Pad", "Cable Spine", "Standing Desk", "Footrest"},
            ProductCategory.OUTDOOR, new String[]{"Camp Stove", "Ti Mug", "Insulated Flask", "Headlamp", "Dry Bag", "Packing Cube"}
    );

    private static final String[] ADJECTIVES = {
            "Compact", "Studio", "Modular", "Precision", "Everyday",
            "Pro", "Lightweight", "Insulated", "Essential", "Aero"
    };

    private final CatalogueProperties properties;
    private final ProductValidationService validationService;

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final AtomicLong idSequence = new AtomicLong(0);

    private final List<Product> products = new ArrayList<>();
    private final Map<Long, Product> byId = new HashMap<>();
    private final Map<String, Long> idBySku = new HashMap<>();
    private final Map<ProductCategory, List<Product>> byCategory = new EnumMap<>(ProductCategory.class);

    private volatile long lastSeedDurationNanos = 0L;

    public ProductCatalogueService(CatalogueProperties properties, ProductValidationService validationService) {
        this.properties = properties;
        this.validationService = validationService;
        for (ProductCategory category : ProductCategory.values()) {
            byCategory.put(category, new ArrayList<>());
        }
    }

    public TimingMetrics seed(int count, long randomSeed) {
        if (count < 0 || count > 250_000) {
            throw ApiException.badRequest("INVALID_SEED_COUNT", "Seed count must be between 0 and 250000");
        }
        long start = System.nanoTime();
        Random rng = new Random(randomSeed);
        ProductCategory[] categories = ProductCategory.values();
        Instant baseTime = Instant.parse("2025-01-01T00:00:00Z");

        List<Product> generated = new ArrayList<>(count);
        Map<Long, Product> nextById = new HashMap<>(Math.max(16, (int) (count / 0.75) + 1));
        Map<String, Long> nextIdBySku = new HashMap<>(Math.max(16, (int) (count / 0.75) + 1));
        Map<ProductCategory, List<Product>> nextByCategory = new EnumMap<>(ProductCategory.class);
        for (ProductCategory category : categories) {
            nextByCategory.put(category, new ArrayList<>(Math.max(16, count / categories.length + 1)));
        }

        for (int i = 1; i <= count; i++) {
            ProductCategory cat = categories[rng.nextInt(categories.length)];
            String[] catNouns = NOUNS.get(cat);
            String noun = catNouns[rng.nextInt(catNouns.length)];
            String adj = ADJECTIVES[rng.nextInt(ADJECTIVES.length)];
            String brand = BRANDS[rng.nextInt(BRANDS.length)];
            double rawPrice = 9.0 + rng.nextDouble() * 1190.0;
            BigDecimal price = BigDecimal.valueOf(rawPrice).setScale(2, RoundingMode.HALF_UP);
            int stock = rng.nextInt(10) == 0 ? 0 : 1 + rng.nextInt(320);
            double rating = Math.round((2.6 + rng.nextDouble() * 2.4) * 10.0) / 10.0;
            boolean active = rng.nextInt(20) != 0;
            String sku = cat.name().substring(0, 3) + "-" + String.format("%06d", i);
            Instant createdAt = baseTime.plusSeconds(rng.nextInt(60 * 60 * 24 * 500));

            Product product = new Product(
                    i,
                    sku,
                    brand + " " + adj + " " + noun,
                    cat,
                    brand,
                    adj + " " + noun.toLowerCase() + " built for dependable daily performance.",
                    price,
                    stock,
                    rating,
                    active,
                    createdAt
            );
            generated.add(product);
            nextById.put(product.id(), product);
            nextIdBySku.put(product.sku(), product.id());
            nextByCategory.get(cat).add(product);
        }

        lock.writeLock().lock();
        try {
            products.clear();
            products.addAll(generated);
            byId.clear();
            byId.putAll(nextById);
            idBySku.clear();
            idBySku.putAll(nextIdBySku);
            for (ProductCategory category : categories) {
                List<Product> bucket = byCategory.get(category);
                bucket.clear();
                bucket.addAll(nextByCategory.get(category));
            }
            idSequence.set(count);
        } finally {
            lock.writeLock().unlock();
        }

        long durationNanos = System.nanoTime() - start;
        this.lastSeedDurationNanos = durationNanos;
        long budgetMs = properties.performance().budgets().seedMs();
        return TimingMetrics.from(durationNanos, budgetMs, null);
    }

    public int clear() {
        lock.writeLock().lock();
        try {
            int removed = products.size();
            products.clear();
            byId.clear();
            idBySku.clear();
            for (ProductCategory category : ProductCategory.values()) {
                byCategory.get(category).clear();
            }
            idSequence.set(0);
            lastSeedDurationNanos = 0L;
            return removed;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public PageResult<Product> query(ProductQuery query, Long jwtVerifyNanos) {
        long start = System.nanoTime();
        boolean complex = query.search() != null
                || query.minPrice() != null
                || query.maxPrice() != null
                || query.minRating() != null
                || Boolean.TRUE.equals(query.inStockOnly())
                || (query.sortSpecs() != null && !query.sortSpecs().isEmpty());

        List<Product> pageSlice;
        long totalItems;
        int totalPages;

        lock.readLock().lock();
        try {
            List<Product> source = query.category() != null
                    ? byCategory.get(query.category())
                    : products;

            if (source.isEmpty()) {
                pageSlice = List.of();
                totalItems = 0L;
                totalPages = 0;
            } else {
                List<Product> filtered = new ArrayList<>(Math.min(source.size(), 1024));
                for (Product p : source) {
                    if (matches(p, query)) {
                        filtered.add(p);
                    }
                }
                totalItems = filtered.size();
                totalPages = totalItems == 0 ? 0 : (int) ((totalItems + query.size() - 1) / query.size());

                long offset = (long) query.page() * query.size();
                if (totalItems == 0 || offset >= totalItems) {
                    pageSlice = List.of();
                } else {
                    Comparator<Product> comparator = buildComparator(query.sortSpecs());
                    if (comparator != null && filtered.size() > 1) {
                        filtered.sort(comparator);
                    }
                    int fromIndex = (int) offset;
                    int toIndex = (int) Math.min(totalItems, offset + query.size());
                    pageSlice = List.copyOf(filtered.subList(fromIndex, toIndex));
                }
            }
        } finally {
            lock.readLock().unlock();
        }

        long durationNanos = System.nanoTime() - start;
        long budgetMs = complex
                ? properties.performance().budgets().filterAndSortMs()
                : properties.performance().budgets().queryMs();

        boolean hasNext = totalPages > 0 && query.page() + 1 < totalPages;
        boolean hasPrev = totalPages > 0 && query.page() > 0;
        return new PageResult<>(
                pageSlice,
                query.page(),
                query.size(),
                totalItems,
                totalPages,
                hasNext,
                hasPrev,
                TimingMetrics.from(durationNanos, budgetMs, jwtVerifyNanos)
        );
    }

    public ProductResult getById(long id, Long jwtVerifyNanos) {
        if (id <= 0) {
            throw ApiException.badRequest("INVALID_ID", "Product ID must be a positive integer");
        }
        long start = System.nanoTime();
        Product found;
        lock.readLock().lock();
        try {
            found = byId.get(id);
        } finally {
            lock.readLock().unlock();
        }
        long durationNanos = System.nanoTime() - start;
        if (found == null) {
            throw ApiException.notFound("Product " + id + " was not found");
        }
        return new ProductResult(found, TimingMetrics.from(durationNanos, properties.performance().budgets().lookupMs(), jwtVerifyNanos));
    }

    public Product create(ProductDtos.CreateProductRequest request) {
        ProductCategory category = validationService.validateCategoryOrThrow(request.category());
        String sku = request.sku().trim().toUpperCase();

        lock.writeLock().lock();
        try {
            if (idBySku.containsKey(sku)) {
                throw ApiException.conflict("Product with SKU '" + sku + "' already exists");
            }
            long id = idSequence.incrementAndGet();
            Product product = new Product(
                    id,
                    sku,
                    request.name().trim(),
                    category,
                    request.brand().trim(),
                    request.description() != null ? request.description().trim() : "",
                    request.price().setScale(2, RoundingMode.HALF_UP),
                    request.stock(),
                    request.rating(),
                    request.active() == null || request.active(),
                    Instant.now()
            );
            products.add(product);
            byId.put(id, product);
            idBySku.put(sku, id);
            byCategory.get(category).add(product);
            return product;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public Product update(long id, ProductDtos.UpdateProductRequest request) {
        if (id <= 0) {
            throw ApiException.badRequest("INVALID_ID", "Product ID must be a positive integer");
        }
        ProductCategory newCategory = validationService.validateCategoryOrThrow(request.category());

        lock.writeLock().lock();
        try {
            Product existing = byId.get(id);
            if (existing == null) {
                throw ApiException.notFound("Product " + id + " was not found");
            }
            Product updated = new Product(
                    existing.id(),
                    existing.sku(),
                    request.name().trim(),
                    newCategory,
                    request.brand().trim(),
                    request.description() != null ? request.description().trim() : "",
                    request.price().setScale(2, RoundingMode.HALF_UP),
                    request.stock(),
                    request.rating(),
                    request.active(),
                    existing.createdAt()
            );

            byId.put(id, updated);
            int idx = products.indexOf(existing);
            if (idx >= 0) {
                products.set(idx, updated);
            }
            if (existing.category() != newCategory) {
                byCategory.get(existing.category()).remove(existing);
                byCategory.get(newCategory).add(updated);
            } else {
                List<Product> bucket = byCategory.get(newCategory);
                int bIdx = bucket.indexOf(existing);
                if (bIdx >= 0) {
                    bucket.set(bIdx, updated);
                }
            }
            return updated;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void delete(long id) {
        if (id <= 0) {
            throw ApiException.badRequest("INVALID_ID", "Product ID must be a positive integer");
        }
        lock.writeLock().lock();
        try {
            Product existing = byId.remove(id);
            if (existing == null) {
                throw ApiException.notFound("Product " + id + " was not found");
            }
            idBySku.remove(existing.sku());
            products.remove(existing);
            byCategory.get(existing.category()).remove(existing);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public ProductDtos.AdminStatsResponse stats() {
        long start = System.nanoTime();
        int total;
        long activeCount = 0;
        long inStockCount = 0;
        Map<String, Long> categoryCounts = new LinkedHashMap<>();

        lock.readLock().lock();
        try {
            total = products.size();
            for (ProductCategory cat : ProductCategory.values()) {
                categoryCounts.put(cat.name(), (long) byCategory.get(cat).size());
            }
            for (Product p : products) {
                if (p.active()) activeCount++;
                if (p.stock() > 0) inStockCount++;
            }
        } finally {
            lock.readLock().unlock();
        }
        long queryNanos = System.nanoTime() - start;
        long seedNanos = this.lastSeedDurationNanos;
        long seedBudgetMs = properties.performance().budgets().seedMs();
        double seedMs = Math.round((seedNanos / 1_000_000.0) * 1000.0) / 1000.0;
        boolean seedWithin = seedNanos <= seedBudgetMs * 1_000_000L;

        return new ProductDtos.AdminStatsResponse(
                total, activeCount, inStockCount, categoryCounts,
                seedNanos, seedMs, seedBudgetMs, seedWithin, queryNanos
        );
    }

    public int count() {
        lock.readLock().lock();
        try {
            return products.size();
        } finally {
            lock.readLock().unlock();
        }
    }

    private boolean matches(Product p, ProductQuery q) {
        if (q.activeOnly() != null && p.active() != q.activeOnly()) {
            return false;
        }
        if (Boolean.TRUE.equals(q.inStockOnly()) && p.stock() <= 0) {
            return false;
        }
        if (q.minPrice() != null && p.price().compareTo(q.minPrice()) < 0) {
            return false;
        }
        if (q.maxPrice() != null && p.price().compareTo(q.maxPrice()) > 0) {
            return false;
        }
        if (q.minRating() != null && p.rating() < q.minRating()) {
            return false;
        }
        if (q.search() != null) {
            String term = q.search();
            boolean hit = p.name().toLowerCase().contains(term)
                    || p.brand().toLowerCase().contains(term)
                    || p.sku().toLowerCase().contains(term);
            if (!hit) {
                return false;
            }
        }
        return true;
    }

    private Comparator<Product> buildComparator(List<ProductQuery.SortSpec> specs) {
        if (specs == null || specs.isEmpty()) {
            return null;
        }
        Comparator<Product> combined = null;
        for (ProductQuery.SortSpec spec : specs) {
            Comparator<Product> single = switch (spec.field()) {
                case "price" -> Comparator.comparing(Product::price);
                case "rating" -> Comparator.comparingDouble(Product::rating);
                case "stock" -> Comparator.comparingInt(Product::stock);
                case "name" -> Comparator.comparing(Product::name, String.CASE_INSENSITIVE_ORDER);
                case "createdAt" -> Comparator.comparing(Product::createdAt);
                default -> Comparator.comparingLong(Product::id);
            };
            if (!spec.ascending()) {
                single = single.reversed();
            }
            combined = combined == null ? single : combined.thenComparing(single);
        }
        return combined;
    }

    public record ProductResult(Product product, TimingMetrics timings) {}
}
