package com.example.catalogue.security;

import java.util.List;

public record AuthUser(
        String username,
        List<String> roles
) {}
