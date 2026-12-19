package com.example.catalogue.domain;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        String correlationId,
        Map<String, String> fieldErrors
) {
    public static ErrorResponse of(int status, String error, String code, String message, String path, String correlationId) {
        return new ErrorResponse(Instant.now(), status, error, code, message, path, correlationId, null);
    }

    public static ErrorResponse validation(int status, String message, String path, String correlationId, Map<String, String> fieldErrors) {
        return new ErrorResponse(Instant.now(), status, "Bad Request", "VALIDATION_FAILED", message, path, correlationId, fieldErrors);
    }
}
