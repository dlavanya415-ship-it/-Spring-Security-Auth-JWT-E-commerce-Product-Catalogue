package com.example.catalogue;

import com.example.catalogue.config.CatalogueProperties;
import com.example.catalogue.domain.TimingMetrics;
import com.example.catalogue.security.JwtService;
import com.example.catalogue.service.ProductCatalogueService;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductBenchmarkTest {

    private static final Logger log = LoggerFactory.getLogger(ProductBenchmarkTest.class);

    @Autowired private ProductCatalogueService catalogueService;
    @Autowired private CatalogueProperties properties;
    @Autowired private JwtService jwtService;
    @Autowired private MockMvc mvc;

    @Test
    void twentyThousandRecordSeedFilterAndPaginationMeetBudgets() throws Exception {
        int seedCount = properties.seed().count();
        TimingMetrics seedTiming = catalogueService.seed(seedCount, properties.seed().randomSeed());
        assertEquals(seedCount, catalogueService.count());
        assertTrue(seedTiming.withinBudget(),
                () -> "Seed exceeded budget: " + seedTiming.operationMs() + "ms > " + seedTiming.budgetMs() + "ms");

        String token = jwtService.issueToken("bench-user", List.of("ROLE_USER")).value();

        // Warm-up pass
        mvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        long tPageNs = timedGet(token, "/api/v1/products?page=0&size=25");
        long tFilterNs = timedGet(token, "/api/v1/products?category=AUDIO&minPrice=50&maxPrice=900&minRating=3.5&inStock=true&sort=price,desc&page=0&size=25");
        long tSearchNs = timedGet(token, "/api/v1/products?q=studio&sort=rating,desc;price,asc&page=0&size=50");
        long tDeepNs = timedGet(token, "/api/v1/products?page=799&size=25");
        long tLookupNs = timedGet(token, "/api/v1/products/10000");

        CatalogueProperties.PerformanceProperties.Budgets budgets = properties.performance().budgets();
        log.info("=== 20,000-Record JVM Benchmark (System.nanoTime) ===");
        log.info("Seed {} records : {} ms (budget {} ms)", seedCount, seedTiming.operationMs(), budgets.seedMs());
        log.info("Unfiltered page 0 : {} ms (budget {} ms)", toMs(tPageNs), budgets.queryMs());
        log.info("Filter + sort     : {} ms (budget {} ms)", toMs(tFilterNs), budgets.filterAndSortMs());
        log.info("Search + multiSort: {} ms (budget {} ms)", toMs(tSearchNs), budgets.filterAndSortMs());
        log.info("Deep page 799     : {} ms (budget {} ms)", toMs(tDeepNs), budgets.filterAndSortMs());
        log.info("Single ID lookup  : {} ms (budget {} ms)", toMs(tLookupNs), budgets.lookupMs());

        assertTrue(toMs(tPageNs) <= budgets.queryMs());
        assertTrue(toMs(tFilterNs) <= budgets.filterAndSortMs());
        assertTrue(toMs(tSearchNs) <= budgets.filterAndSortMs());
        assertTrue(toMs(tDeepNs) <= budgets.filterAndSortMs());
        assertTrue(toMs(tLookupNs) <= budgets.lookupMs());
    }

    private long timedGet(String token, String uri) throws Exception {
        long start = System.nanoTime();
        MvcResult result = mvc.perform(get(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Execution-Time-Nanos"))
                .andReturn();
        long wallNs = System.nanoTime() - start;
        String headerVal = result.getResponse().getHeader("X-Execution-Time-Nanos");
        assertNotNull(headerVal);
        long serverNs = Long.parseLong(headerVal);
        assertTrue(serverNs >= 0L && wallNs >= serverNs);
        return serverNs;
    }

    private static double toMs(long ns) {
        return Math.round((ns / 1_000_000.0) * 1000.0) / 1000.0;
    }
}
