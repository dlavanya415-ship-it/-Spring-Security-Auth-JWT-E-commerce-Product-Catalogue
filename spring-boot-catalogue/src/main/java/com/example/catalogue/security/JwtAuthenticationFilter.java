package com.example.catalogue.security;

import com.example.catalogue.config.CatalogueProperties;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ATTR_AUTH_ERROR = "jwtAuthError";
    public static final String ATTR_JWT_VERIFY_NANOS = "jwtVerifyNanos";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final int maxHeaderBytes;

    public JwtAuthenticationFilter(JwtService jwtService, CatalogueProperties properties) {
        this.jwtService = jwtService;
        this.maxHeaderBytes = properties.security().jwt().maxHeaderBytes();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || authHeader.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        if (authHeader.getBytes(StandardCharsets.UTF_8).length > maxHeaderBytes) {
            SecurityContextHolder.clearContext();
            request.setAttribute(ATTR_AUTH_ERROR, "Authorization header exceeds maximum permitted size");
            filterChain.doFilter(request, response);
            return;
        }

        if (!authHeader.startsWith(BEARER_PREFIX)) {
            SecurityContextHolder.clearContext();
            request.setAttribute(ATTR_AUTH_ERROR, "Authorization scheme must be Bearer");
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            SecurityContextHolder.clearContext();
            request.setAttribute(ATTR_AUTH_ERROR, "Bearer token is empty");
            filterChain.doFilter(request, response);
            return;
        }

        try {
            JwtService.VerifiedToken verified = jwtService.verify(token);
            List<SimpleGrantedAuthority> authorities = verified.user().roles().stream()
                    .map(SimpleGrantedAuthority::new)
                    .toList();

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(verified.user(), null, authorities);
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);

            request.setAttribute(ATTR_JWT_VERIFY_NANOS, verified.verifyDurationNanos());
            response.setHeader("X-JWT-Verify-Nanos", String.valueOf(verified.verifyDurationNanos()));
        } catch (JwtException | IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();
            request.setAttribute(ATTR_AUTH_ERROR, "Invalid or expired authentication token");
        }

        filterChain.doFilter(request, response);
    }
}
