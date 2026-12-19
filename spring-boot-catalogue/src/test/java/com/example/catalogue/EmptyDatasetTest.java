package com.example.catalogue;

import com.example.catalogue.security.JwtService;
import com.example.catalogue.service.ProductCatalogueService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmptyDatasetTest {

    @Autowired private MockMvc mvc;
    @Autowired private ProductCatalogueService catalogueService;
    @Autowired private JwtService jwtService;

    private String adminToken;

    @BeforeEach
    void emptyStore() {
        catalogueService.clear();
        adminToken = jwtService.issueToken("admin", List.of("ROLE_ADMIN", "ROLE_USER")).value();
    }

    @Test
    void queryAndPaginationHandleZeroRecordsCleanly() throws Exception {
        mvc.perform(get("/api/v1/products")
                        .param("page", "0")
                        .param("size", "25")
                        .param("category", "ELECTRONICS")
                        .param("sort", "price,desc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.totalItems").value(0))
                .andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.hasPrevious").value(false));
    }

    @Test
    void itemEndpointsReturn404AndStatsReturnZeros() throws Exception {
        mvc.perform(get("/api/v1/products/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mvc.perform(delete("/api/v1/products/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        mvc.perform(put("/api/v1/products/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Missing Item",
                                  "category": "BOOKS",
                                  "brand": "Bramwell",
                                  "description": "Not present",
                                  "price": 19.99,
                                  "stock": 5,
                                  "rating": 4.0,
                                  "active": true
                                }
                                """))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/admin/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts").value(0))
                .andExpect(jsonPath("$.activeProducts").value(0))
                .andExpect(jsonPath("$.inStockProducts").value(0));
    }
}
