package com.example.catalogue.exception;

import com.example.catalogue.domain.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        String cid = correlationId(request);
        ErrorResponse body = ex.getFieldErrors() != null && !ex.getFieldErrors().isEmpty()
                ? ErrorResponse.validation(ex.getStatus().value(), ex.getMessage(), request.getRequestURI(), cid, ex.getFieldErrors())
                : ErrorResponse.of(ex.getStatus().value(), ex.getStatus().getReasonPhrase(), ex.getCode(), ex.getMessage(), request.getRequestURI(), cid);
        return ResponseEntity.status(ex.getStatus()).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage() != null ? fieldError.getDefaultMessage() : "Invalid value");
        }
        return ResponseEntity.badRequest().body(
                ErrorResponse.validation(400, "Request body failed validation", request.getRequestURI(), correlationId(request), errors)
        );
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidation(HandlerMethodValidationException ex, HttpServletRequest request) {
        return ResponseEntity.badRequest().body(
                ErrorResponse.of(400, "Bad Request", "VALIDATION_FAILED", "One or more request parameters are invalid", request.getRequestURI(), correlationId(request))
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String param = ex.getName();
        String expected = ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "valid type";
        Map<String, String> fields = Map.of(param, "Expected type " + expected);
        return ResponseEntity.badRequest().body(
                ErrorResponse.validation(400, "Invalid parameter type for '" + param + "'", request.getRequestURI(), correlationId(request), fields)
        );
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(MissingServletRequestParameterException ex, HttpServletRequest request) {
        Map<String, String> fields = Map.of(ex.getParameterName(), "Parameter is required");
        return ResponseEntity.badRequest().body(
                ErrorResponse.validation(400, "Missing required parameter '" + ex.getParameterName() + "'", request.getRequestURI(), correlationId(request), fields)
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleMalformedJson(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return ResponseEntity.badRequest().body(
                ErrorResponse.of(400, "Bad Request", "MALFORMED_JSON", "Request body must be valid JSON matching the expected schema", request.getRequestURI(), correlationId(request))
        );
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(
                ErrorResponse.of(405, "Method Not Allowed", "METHOD_NOT_ALLOWED", "HTTP method is not supported for this endpoint", request.getRequestURI(), correlationId(request))
        );
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMedia(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(
                ErrorResponse.of(415, "Unsupported Media Type", "UNSUPPORTED_MEDIA_TYPE", "Content-Type must be application/json", request.getRequestURI(), correlationId(request))
        );
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ErrorResponse> handleNotFound(Exception ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                ErrorResponse.of(404, "Not Found", "ENDPOINT_NOT_FOUND", "The requested resource does not exist", request.getRequestURI(), correlationId(request))
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                ErrorResponse.of(403, "Forbidden", "ACCESS_DENIED", "Insufficient role permissions for this resource", request.getRequestURI(), correlationId(request))
        );
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                ErrorResponse.of(401, "Unauthorized", "UNAUTHORIZED", "Authentication is required", request.getRequestURI(), correlationId(request))
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        String cid = correlationId(request);
        log.error("Unhandled exception [correlationId={}] on {} {}", cid, request.getMethod(), request.getRequestURI(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                ErrorResponse.of(500, "Internal Server Error", "INTERNAL_ERROR", "An unexpected error occurred. Reference correlationId when reporting.", request.getRequestURI(), cid)
        );
    }

    public static String correlationId(HttpServletRequest request) {
        Object existing = request.getAttribute("correlationId");
        if (existing instanceof String s && !s.isBlank()) {
            return s;
        }
        String generated = UUID.randomUUID().toString();
        request.setAttribute("correlationId", generated);
        return generated;
    }
}
