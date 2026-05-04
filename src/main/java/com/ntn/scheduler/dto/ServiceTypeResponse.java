package com.ntn.scheduler.dto;

/**
 * Response DTO for a service type.
 * {@code bufferMinutes} is extra time reserved after the service —
 * bays and technicians are blocked for {@code durationMinutes + bufferMinutes} in total.
 */
public record ServiceTypeResponse(
        Long id,
        String name,
        String description,
        int durationMinutes,
        int bufferMinutes
) {}


