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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndRbacIntegrationTest {

    private static final String ADMIN_RAW = "Adm!" + randomToken(10);
    private static final String USER_RAW = "Usr!" + randomToken(10);
    private static final String TEST_SECRET = randomToken(40);

    @DynamicPropertySource
    static void registerDynamicProps(DynamicPropertyRegistry registry) {
        BCryptPasswordEncoder enc = new BCryptPasswordEncoder(10);
        registry.add("catalogue.security.jwt.secret", () -> TEST_SECRET);
        registry.add("catalogue.security.users.admin-username", () -> "testadmin");
        registry.add("catalogue.security.users.admin-password-hash", () -> enc.encode(ADMIN_RAW));
        registry.add("catalogue.security.users.user-username", () -> "testuser");
        registry.add("catalogue.security.users.user-password-hash", () -> enc.encode(USER_RAW));
    }

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private ProductCatalogueService catalogueService;

    private String userToken;
    private String adminToken;

    @BeforeEach
    void setup() {
        catalogueService.seed(25, 99L);
        userToken = jwtService.issueToken("testuser", List.of("ROLE_USER")).value();
        adminToken = jwtService.issueToken("testadmin", List.of("ROLE_ADMIN", "ROLE_USER")).value();
    }

    @Test
    void healthIsPublicAndProductsRequireAuth() throws Exception {
        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mvc.perform(get("/api/v1/products"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void rejectsTamperedUnsignedAndOversizedTokens() throws Exception {
        mvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken + "tamper"))
                .andExpect(status().isUnauthorized());

        String noneHeader = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String body = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"testadmin\",\"iss\":\"catalogue-test-suite\",\"roles\":[\"ROLE_ADMIN\"]}".getBytes(StandardCharsets.UTF_8));
        mvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + noneHeader + "." + body + "."))
                .andExpect(status().isUnauthorized());

        String huge = "Bearer " + "x".repeat(5000);
        mvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, huge))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesRoleMatrixBetweenUserAndAdmin() throws Exception {
        mvc.perform(get("/api/v1/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Execution-Time-Nanos"))
                .andExpect(header().exists("X-JWT-Verify-Nanos"));

        String createBody = """
                {
                  "sku": "NEW-900001",
                  "name": "Field Pack",
                  "category": "OUTDOOR",
                  "brand": "Kestrel",
                  "description": "Weatherproof day pack",
                  "price": 129.50,
                  "stock": 14,
                  "rating": 4.6
                }
                """;

        mvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mvc.perform(get("/api/v1/admin/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("NEW-900001"));

        mvc.perform(get("/api/v1/admin/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts").value(26));
    }

    @Test
    void loginIssuesJwtAndRejectsBadPassword() throws Exception {
        String okBody = "{\"username\":\"testadmin\",\"password\":\"" + ADMIN_RAW + "\"}";
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(okBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"));

        String badBody = "{\"username\":\"testadmin\",\"password\":\"wrong-password\"}";
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private static String randomToken(int byteLen) {
        byte[] b = new byte[byteLen];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
