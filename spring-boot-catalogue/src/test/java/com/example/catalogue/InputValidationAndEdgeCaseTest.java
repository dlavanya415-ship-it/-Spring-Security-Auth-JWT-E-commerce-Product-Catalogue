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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InputValidationAndEdgeCaseTest {

    @Autowired private MockMvc mvc;
    @Autowired private ProductCatalogueService catalogueService;
    @Autowired private JwtService jwtService;

    private String adminToken;

    @BeforeEach
    void setup() {
        catalogueService.seed(50, 7L);
        adminToken = jwtService.issueToken("admin", List.of("ROLE_ADMIN", "ROLE_USER")).value();
    }

    @Test
    void rejectsWrongTypeAndMalformedQueryParamsWithout500() throws Exception {
        mvc.perform(get("/api/v1/products?page=abc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mvc.perform(get("/api/v1/products?minPrice=notanumber")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/products?minRating=NaN")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/products/not-an-id")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsOversizedNegativeAndContradictoryBounds() throws Exception {
        mvc.perform(get("/api/v1/products?q=" + "a".repeat(120))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.q").exists());

        mvc.perform(get("/api/v1/products?size=5000")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.size").exists());

        mvc.perform(get("/api/v1/products?page=-1&size=0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.page").exists())
                .andExpect(jsonPath("$.fieldErrors.size").exists());

        mvc.perform(get("/api/v1/products?minPrice=500&maxPrice=100")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.priceRange").exists());

        mvc.perform(get("/api/v1/products?category=UNKNOWN&sort=dropTable,desc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.category").exists())
                .andExpect(jsonPath("$.fieldErrors.sort").exists());
    }

    @Test
    void rejectsMalformedJsonUnknownPropertiesAndOversizedFields() throws Exception {
        mvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{broken-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));

        mvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sku": "bad sku",
                                  "name": "x",
                                  "category": "AUDIO",
                                  "brand": "Kestrel",
                                  "price": -10,
                                  "stock": -1,
                                  "rating": 9.5
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.sku").exists())
                .andExpect(jsonPath("$.fieldErrors.price").exists())
                .andExpect(jsonPath("$.fieldErrors.stock").exists())
                .andExpect(jsonPath("$.fieldErrors.rating").exists());
    }

    @Test
    void handlesBlankSearchAndControlCharsGracefully() throws Exception {
        mvc.perform(get("/api/v1/products")
                        .param("q", "   ")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(50));

        mvc.perform(get("/api/v1/products")
                        .param("q", "ok\u0000bad")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.q").exists());
    }
}
