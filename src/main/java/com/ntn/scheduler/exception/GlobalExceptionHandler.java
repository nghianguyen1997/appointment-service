package com.ntn.scheduler.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /**
     * Handles all domain exceptions via a pattern-matching switch over the sealed
     * {@link SchedulerException} hierarchy — the compiler verifies exhaustiveness.
     */
    @ExceptionHandler(SchedulerException.class)
    public ProblemDetail handleSchedulerException(SchedulerException ex) {
        var pd = switch (ex) {
            case ResourceNotFoundException e -> {
                log.warn("Resource not found: {}", e.getMessage());
                yield problemDetail(HttpStatus.NOT_FOUND, e.getMessage(), "/errors/not-found");
            }
            case NoAvailabilityException e -> {
                log.warn("No availability: {}", e.getMessage());
                yield problemDetail(HttpStatus.CONFLICT, e.getMessage(), "/errors/no-availability");
            }
            case InvalidOperationException e -> {
                log.warn("Invalid operation: {}", e.getMessage());
                yield problemDetail(HttpStatus.BAD_REQUEST, e.getMessage(), "/errors/invalid-operation");
            }
            default -> throw new IllegalStateException("Unexpected value: " + ex);
        };
        pd.setProperty("timestamp", Instant.now());
        return pd;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        var fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        fe -> fe.getDefaultMessage() != null ? fe.getDefaultMessage() : "Invalid value",
                        (a, b) -> a
                ));
        log.warn("Validation failed: {}", fieldErrors);
        var pd = problemDetail(HttpStatus.BAD_REQUEST, "Validation failed", "/errors/validation");
        pd.setProperty("timestamp", Instant.now());
        pd.setProperty("fieldErrors", fieldErrors);
        return pd;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGeneric(Exception ex) {
        log.error("Unexpected error", ex);
        var pd = problemDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", "/errors/internal");
        pd.setProperty("timestamp", Instant.now());
        return pd;
    }

    // ── helpers ──────────────────────────────────────────────────────────────────

    private static ProblemDetail problemDetail(HttpStatus status, String detail, String type) {
        var pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(type));
        return pd;
    }
}
