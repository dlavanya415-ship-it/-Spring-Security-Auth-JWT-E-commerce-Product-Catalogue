# E-commerce Product Catalogue API (Spring Boot 3 / Java 21)

Stateless, role-secured REST API for a 20,000-record e-commerce product catalogue built with **Java 21**, **Spring Boot 3.4.2**, **Spring Security 6**, **JJWT 0.12.6**, and **Maven**.

---

## Quick Start

```bash
cd spring-boot-catalogue
chmod +x run.sh
./run.sh
```

Supported flags:

| Command | Action |
| :--- | :--- |
| `./run.sh` | Verifies Java 21+ & Maven, runs `mvn -B clean verify`, generates an ephemeral `JWT_SECRET` if unset, and starts the server on port `8080`. |
| `./run.sh --test-only` | Builds and executes all JUnit 5, MockMvc, security, empty-dataset, and 20,000-record benchmark tests without launching the server. |
| `./run.sh --build-only` | Packages `target/ecommerce-product-catalogue.jar` (skips tests). |
| `./run.sh --skip-tests` | Packages without running tests and launches the server. |

To enable `POST /api/v1/auth/login` against a running server, supply BCrypt password hashes via environment variables (see `.env.example`):

```bash
export JWT_SECRET="$(openssl rand -base64 48 | tr -d '\n')"
export APP_ADMIN_PASSWORD_HASH='<bcrypt-cost-10-hash>'
export APP_USER_PASSWORD_HASH='<bcrypt-cost-10-hash>'
./run.sh --skip-tests
```

> **Fail-closed default:** When `APP_ADMIN_PASSWORD_HASH` and `APP_USER_PASSWORD_HASH` are blank, the server starts with zero bootstrap accounts rather than falling back to hardcoded credentials.

---

## Externalized Configuration (`src/main/resources/application.yml`)

All security parameters, dataset sizing, query guardrails, and latency budgets are bound to validated Java 21 records in `CatalogueProperties`:

| Key | Env Override | Default | Purpose |
| :--- | :--- | :--- | :--- |
| `catalogue.security.jwt.secret` | `JWT_SECRET` | `""` (required) | HS256 signing secret; startup fails fast if blank or `< 32 bytes`. |
| `catalogue.security.jwt.issuer` | `JWT_ISSUER` | `ecommerce-catalogue-api` | Expected `iss` claim pinned during verification. |
| `catalogue.security.jwt.ttl-seconds` | `JWT_TTL_SECONDS` | `900` | Access token lifetime (15 min). |
| `catalogue.security.jwt.clock-skew-seconds` | `JWT_CLOCK_SKEW_SECONDS` | `30` | Permitted clock drift between issuer and verifier. |
| `catalogue.security.jwt.max-header-bytes` | `JWT_MAX_HEADER_BYTES` | `4096` | Upper bound on `Authorization` header size before parsing. |
| `catalogue.seed.enabled` | `CATALOGUE_SEED_ENABLED` | `true` | Enables deterministic startup seeding via `SeedRunner`. |
| `catalogue.seed.count` | `CATALOGUE_SEED_COUNT` | `20000` | Records generated at boot (`0..250000`). |
| `catalogue.seed.random-seed` | `CATALOGUE_SEED_RANDOM_SEED` | `42` | Deterministic PRNG seed for reproducible benchmarks. |
| `catalogue.query.default-page` / `default-size` | — | `0` / `25` | Default pagination values when omitted. |
| `catalogue.query.max-size` / `max-page` | — | `100` / `10000` | Hard pagination bounds to prevent memory/offset abuse. |
| `catalogue.query.max-search-length` | — | `80` | Max search query length; control chars rejected. |
| `catalogue.query.max-sort-fields` | — | `2` | Max comma-separated sort specs per request. |
| `catalogue.performance.budgets.seed-ms` | `PERF_BUDGET_SEED_MS` | `2500` | Max allowed time to seed 20,000 products. |
| `catalogue.performance.budgets.query-ms` | `PERF_BUDGET_QUERY_MS` | `50` | Unfiltered paginated read budget. |
| `catalogue.performance.budgets.filter-and-sort-ms` | `PERF_BUDGET_FILTER_SORT_MS` | `75` | Filtered + sorted query budget across 20,000 records. |
| `catalogue.performance.budgets.lookup-ms` | `PERF_BUDGET_LOOKUP_MS` | `5` | Primary-key `GET /api/v1/products/{id}` budget. |
| `catalogue.performance.budgets.auth-ms` | `PERF_BUDGET_AUTH_MS` | `300` | BCrypt verify + JWT mint budget. |
| `catalogue.performance.budgets.jwt-verify-ms` | `PERF_BUDGET_JWT_VERIFY_MS` | `5` | Per-request JWT parse/signature verification budget. |

---

## REST Endpoints & Access Matrix

| Method & Path | Access | Notes |
| :--- | :--- | :--- |
| `GET /api/v1/health` | Public | Minimal `{ status, timestamp }` probe; exposes no internals. |
| `POST /api/v1/auth/login` | Public | Verifies BCrypt hash, returns HS256 Bearer token + expiry + `X-Execution-Time-Nanos`. |
| `GET /api/v1/auth/me` | `ROLE_USER`, `ROLE_ADMIN` | Returns principal username, roles, issuer, and `jwtVerifyNanos`. |
| `GET /api/v1/products` | `ROLE_USER`, `ROLE_ADMIN` | Filter (`q`, `category`, `minPrice`, `maxPrice`, `minRating`, `inStock`, `activeOnly`), sort (`sort=price,desc;rating,asc`), paginate (`page`, `size`). |
| `GET /api/v1/products/{id}` | `ROLE_USER`, `ROLE_ADMIN` | O(1) map lookup with `X-Execution-Time-Nanos` and `X-Budget-Status`. |
| `POST /api/v1/products` | `ROLE_ADMIN` | Creates validated product; enforces unique SKU (409 on duplicate). |
| `PUT /api/v1/products/{id}` | `ROLE_ADMIN` | Replaces product and keeps category index synchronized. |
| `DELETE /api/v1/products/{id}` | `ROLE_ADMIN` | Removes product from primary list, ID map, SKU map, and category bucket. |
| `GET /api/v1/admin/stats` | `ROLE_ADMIN` | Returns totals, per-category counts, and last seed `System.nanoTime()` metrics. |
| `POST /api/v1/admin/reseed` | `ROLE_ADMIN` | Deterministic reseed (`0..250000` records). |
| `DELETE /api/v1/admin/products` | `ROLE_ADMIN` | Empties store cleanly for zero-record testing. |

---

## Measured Timings & Performance Budgets

**Verification environment note:** This repository was authored inside a Node.js-only workspace where `java` and `mvn` are not installed. Consequently, **no fabricated JVM `System.nanoTime()` measurements are recorded below**. To capture authoritative Java 21 timings on your machine or in GitHub Actions (`.github/workflows/ci.yml`), run:

```bash
./run.sh --test-only
```

`ProductBenchmarkTest` logs all six `System.nanoTime()` measurements directly to Maven Surefire output and fails the build if any operation exceeds its configured budget:

| Scenario (20,000 records) | Measurement Source | Configured Budget (`application.yml`) | Test Assertion |
| :--- | :--- | :--- | :--- |
| Deterministic seed (20,000 items) | `SeedRunner` / `ProductCatalogueService.seed` | `<= 2500 ms` (`3000 ms` in test profile) | `seedTiming.withinBudget()` |
| Unfiltered page 0 (`size=25`) | `X-Execution-Time-Nanos` header | `<= 50 ms` (`75 ms` in test profile) | `assertTrue(ms <= budget)` |
| Filtered + sorted (`AUDIO`, price, rating, inStock) | `X-Execution-Time-Nanos` header | `<= 75 ms` (`120 ms` in test profile) | `assertTrue(ms <= budget)` |
| Keyword search + multi-sort (`rating,desc;price,asc`) | `X-Execution-Time-Nanos` header | `<= 75 ms` (`120 ms` in test profile) | `assertTrue(ms <= budget)` |
| Deep page (`page=799&size=25`) | `X-Execution-Time-Nanos` header | `<= 75 ms` (`120 ms` in test profile) | `assertTrue(ms <= budget)` |
| Single-item lookup (`GET /products/10000`) | `X-Execution-Time-Nanos` header | `<= 5 ms` (`10 ms` in test profile) | `assertTrue(ms <= budget)` |

> For interactive exploration before running Java locally, the bundled React workbench simulates the exact 20,000-record dataset, filter/sort pipeline, RBAC middleware, and validation responses using `performance.now()` in the browser (clearly labeled as browser simulation).

---

## Design Notes

1. **Layered, record-first architecture:** Domain models (`Product`, `ProductQuery`, `PageResult`, `TimingMetrics`, `ErrorResponse`), DTOs, and configuration bindings use immutable Java 21 `record` types to prevent accidental shared-state mutation.
2. **Thread safety & secondary indexing:** `ProductCatalogueService` guards mutations with a `ReentrantReadWriteLock`, allowing concurrent reads during queries while serializing seed/CRUD writes. A `Map<ProductCategory, List<Product>>` index narrows category-scoped scans by ~8x before sorting/slicing.
3. **Safe pagination math:** Offset calculation widens to `long offset = (long) page * size`, avoiding 32-bit integer overflow on large page numbers, and returns empty slices with `totalPages = 0` when the dataset is empty.
4. **Uniform non-leaking error handling:** Both Spring Security filter failures (`RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`) and MVC/validation failures (`GlobalExceptionHandler`) emit identical `ErrorResponse` JSON objects with a `correlationId`. Stack traces, binding internals, and framework messages are suppressed via `server.error.include-*: never`.

---

## Security Check Summary

| Control | Implementation |
| :--- | :--- |
| Signing key hygiene | `JWT_SECRET` read from environment; startup fails fast if blank or `< 32 bytes` (256 bits). No hardcoded production secrets. |
| Algorithm & claim pinning | Strictly signs with `Jwts.SIG.HS256`; verification calls `.verifyWith(signingKey).requireIssuer(issuer).clockSkewSeconds(...)`, rejecting `alg: none`, wrong issuer, expired tokens, and empty role claims. |
| DoS header bound | `JwtAuthenticationFilter` rejects `Authorization` headers exceeding `maxHeaderBytes` (4096 bytes) before base64/JWT parsing. |
| Credential storage | `InMemoryUserRegistry` accepts only `$2a$`/`$2b$`/`$2y$` BCrypt hashes and runs a dummy BCrypt check on unknown usernames to reduce timing leaks. |
| Authorization | Default-deny matcher (`anyRequest().denyAll()`) paired with both HTTP route rules in `SecurityConfig` and `@PreAuthorize` method annotations. |
| Strict deserialization & validation | `fail-on-unknown-properties: true`, Bean Validation on DTOs, upfront query parameter validation (length caps, control-char ban, finite numeric bounds, category & sort allowlists). |
| Transport & browser headers | `SessionCreationPolicy.STATELESS`, `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `frameOptions().deny()`, `Cache-Control: no-store`, explicit CORS allowlist (`allowCredentials: false`). |

---

## Trade-offs Report

| Choice Made | Alternative | Rationale & Migration Path |
| :--- | :--- | :--- |
| In-memory indexed store (`ArrayList` + `HashMap` + `EnumMap`) | PostgreSQL / JPA | Zero external infra for reproducible 20,000-record benchmarking and fast startup. Trade-off: non-durable, single-node. Migrate behind a `ProductRepository` port with B-tree indexes and full-text `tsvector` for multi-instance production. |
| Symmetric `HS256` JWT | Asymmetric `RS256` / `ES256` with JWKS | Simpler key lifecycle and fast verification for a single-service deployment. Trade-off: any verifier holding the secret can mint tokens. Switch to `RS256` + rotating JWKS endpoint when multiple downstream services verify tokens. |
| Short-lived stateless JWT (15 min) | Server-side session / Redis revocation list | Eliminates per-request DB/cache round-trips. Trade-off: tokens cannot be instantly revoked before expiry. Add a Redis `jti` denylist or opaque refresh-token rotation if immediate logout/revocation is required. |
| `ReentrantReadWriteLock` on mutable lists | Copy-on-write immutable snapshots | Low memory overhead for single-item updates. Trade-off: writes block readers briefly; `products.indexOf`/`remove` on 20k items is O(n). Replace with indexed `ConcurrentSkipListMap` or database persistence if write throughput becomes high. |
| Offset pagination (`page`, `size`) | Keyset / cursor pagination | Matches standard REST catalogue UX and allows random page jumping (e.g., `page=799`). Trade-off: requires sorting the full filtered slice on every request. Add cursor pagination (`after=<lastId,lastSortKey>`) for datasets exceeding ~100k rows. |
| Externalized BCrypt bootstrap users | OAuth2 / OIDC Identity Provider | Self-contained demonstration of Spring Security credential checks without external dependencies. Replace with Keycloak / Auth0 / enterprise OIDC resource-server configuration (`spring-boot-starter-oauth2-resource-server`) for real user populations. |

---

## CI Workflow

`.github/workflows/ci.yml` runs on every `push` (`branches: ["**"]`) and pull request targeting `main`/`master`:

1. Checks out source and installs Eclipse Temurin Java 21 with Maven cache.
2. Executes `mvn -B clean verify` (compiles Java 21, runs `JwtServiceUnitTest`, `AuthAndRbacIntegrationTest`, `EmptyDatasetTest`, `InputValidationAndEdgeCaseTest`, and `ProductBenchmarkTest`).
3. Uploads `target/surefire-reports/` as a 14-day workflow artifact even on failure.
