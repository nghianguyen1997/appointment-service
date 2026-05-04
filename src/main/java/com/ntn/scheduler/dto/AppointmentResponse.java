package com.ntn.scheduler.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.ntn.scheduler.entity.AppointmentStatus;

import java.time.LocalDateTime;

public record AppointmentResponse(
        Long id,
        Long customerId,
        String customerName,
        Long vehicleId,
        String vehicleLicensePlate,
        String vehicleDescription,
        Long serviceTypeId,
        String serviceTypeName,
        Long dealershipId,
        String dealershipName,
        Long serviceBayId,
        String serviceBayNumber,
        Long technicianId,
        String technicianName,

        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime scheduledStart,

        /** Customer-visible service completion time (= scheduledStart + durationMinutes). */
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime scheduledEnd,

        /** Bay and technician blocked until this time (= scheduledEnd + bufferMinutes). */
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime effectiveEnd,

        AppointmentStatus status
) {}


