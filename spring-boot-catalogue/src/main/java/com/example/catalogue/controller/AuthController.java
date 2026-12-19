package com.example.catalogue.controller;

import com.example.catalogue.config.CatalogueProperties;
import com.example.catalogue.dto.AuthDtos.LoginRequest;
import com.example.catalogue.dto.AuthDtos.TokenResponse;
import com.example.catalogue.dto.AuthDtos.UserProfileResponse;
import com.example.catalogue.exception.ApiException;
import com.example.catalogue.security.AuthUser;
import com.example.catalogue.security.InMemoryUserRegistry;
import com.example.catalogue.security.JwtAuthenticationFilter;
import com.example.catalogue.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final InMemoryUserRegistry users;
    private final JwtService tokens;
    private final CatalogueProperties config;

    public AuthController(InMemoryUserRegistry users, JwtService tokens, CatalogueProperties config) {
        this.users = users;
        this.tokens = tokens;
        this.config = config;
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> signIn(@Valid @RequestBody LoginRequest body) {
        long t0 = System.nanoTime();
        AuthUser account = users.authenticate(body.username(), body.password())
                .orElseThrow(() -> ApiException.unauthorized("Credentials rejected"));

        JwtService.IssuedToken minted = tokens.issueToken(account.username(), account.roles());
        long elapsedNs = System.nanoTime() - t0;
        boolean ok = elapsedNs <= config.performance().budgets().authMs() * 1_000_000L;

        TokenResponse payload = new TokenResponse(
                minted.value(),
                "Bearer",
                minted.ttlSeconds(),
                minted.expiresAt(),
                minted.issuer(),
                account.username(),
                minted.roles(),
                elapsedNs
        );
        return ResponseEntity.ok()
                .header("X-Execution-Time-Nanos", Long.toString(elapsedNs))
                .header("X-Budget-Status", ok ? "WITHIN_BUDGET" : "OVER_BUDGET")
                .body(payload);
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> profile(Authentication auth, HttpServletRequest req) {
        AuthUser current = (AuthUser) auth.getPrincipal();
        Long verifyNs = (Long) req.getAttribute(JwtAuthenticationFilter.ATTR_JWT_VERIFY_NANOS);
        return ResponseEntity.ok(new UserProfileResponse(
                current.username(),
                current.roles(),
                config.security().jwt().issuer(),
                verifyNs
        ));
    }
}
