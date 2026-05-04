package com.ntn.scheduler.dto;

public record DealershipResponse(
        Long id,
        String name,
        String location,
        int totalBays,
        int totalTechnicians
) {}


