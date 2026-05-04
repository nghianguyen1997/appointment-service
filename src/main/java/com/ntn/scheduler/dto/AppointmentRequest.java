package com.ntn.scheduler.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public record AppointmentRequest(

        @NotNull(message = "Customer ID is required")
        Long customerId,

        @NotNull(message = "Vehicle ID is required")
        Long vehicleId,

        @NotNull(message = "Service type ID is required")
        Long serviceTypeId,

        @NotNull(message = "Dealership ID is required")
        Long dealershipId,

        @NotNull(message = "Desired start time is required")
        @Future(message = "Appointment must be in the future")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime desiredStartTime
) {}


