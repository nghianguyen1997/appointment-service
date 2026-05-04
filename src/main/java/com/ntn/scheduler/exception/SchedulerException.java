package com.ntn.scheduler.exception;

/**
 * Sealed base class for all domain exceptions in the Appointment Service.
 * <p>
 * Using a sealed hierarchy lets the compiler verify exhaustiveness when
 * pattern-matching on exception types (e.g. in {@code GlobalExceptionHandler}).
 * Permitted subtypes:
 * <ul>
 *   <li>{@link ResourceNotFoundException} → HTTP 404</li>
 *   <li>{@link NoAvailabilityException}   → HTTP 409</li>
 *   <li>{@link InvalidOperationException} → HTTP 400</li>
 * </ul>
 */
public abstract sealed class SchedulerException extends RuntimeException
        permits ResourceNotFoundException, NoAvailabilityException, InvalidOperationException {

    protected SchedulerException(String message) {
        super(message);
    }
}

