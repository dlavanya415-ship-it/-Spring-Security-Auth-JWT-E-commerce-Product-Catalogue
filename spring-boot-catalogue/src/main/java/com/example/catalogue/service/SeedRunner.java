package com.example.catalogue.service;

import com.example.catalogue.config.CatalogueProperties;
import com.example.catalogue.domain.TimingMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class SeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedRunner.class);

    private final CatalogueProperties properties;
    private final ProductCatalogueService catalogueService;

    public SeedRunner(CatalogueProperties properties, ProductCatalogueService catalogueService) {
        this.properties = properties;
        this.catalogueService = catalogueService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.seed().enabled()) {
            log.info("Catalogue startup seeding disabled (catalogue.seed.enabled=false).");
            return;
        }
        int count = properties.seed().count();
        long randomSeed = properties.seed().randomSeed();
        TimingMetrics timing = catalogueService.seed(count, randomSeed);
        log.info(
                "Seeded {} products in {} ms ({} ns) | budget={} ms | withinBudget={}",
                count, timing.operationMs(), timing.operationNanos(), timing.budgetMs(), timing.withinBudget()
        );
    }
}
