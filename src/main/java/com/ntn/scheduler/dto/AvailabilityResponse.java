package com.ntn.scheduler.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;
import java.util.List;

public record AvailabilityResponse(
        Long dealershipId,
        String dealershipName,
        Long serviceTypeId,
        String serviceTypeName,
        int durationMinutes,
        /** Buffer minutes added after service end — next booking cannot start until effectiveEnd. */
        int bufferMinutes,

        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime requestedStart,

        /** Customer-visible service completion time (= requestedStart + durationMinutes). */
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime requestedEnd,

        /** Bay and technician blocked until this time (= requestedEnd + bufferMinutes). */
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime effectiveEnd,

        boolean available,
        int availableBays,
        int availableTechnicians,
        List<String> availableBayNumbers,
        List<String> availableTechnicianNames
) {}


