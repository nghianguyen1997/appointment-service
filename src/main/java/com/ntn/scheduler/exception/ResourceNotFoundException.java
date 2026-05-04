package com.ntn.scheduler.exception;

public final class ResourceNotFoundException extends SchedulerException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public static ResourceNotFoundException of(String resource, Long id) {
        return new ResourceNotFoundException("%s not found with id: %d".formatted(resource, id));
    }
}
