package com.ntn.scheduler.controller;

import com.ntn.scheduler.dto.AvailabilityResponse;
import com.ntn.scheduler.dto.DealershipResponse;
import com.ntn.scheduler.entity.Dealership;
import com.ntn.scheduler.exception.ResourceNotFoundException;
import com.ntn.scheduler.repository.DealershipRepository;
import com.ntn.scheduler.service.AppointmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/dealerships")
@RequiredArgsConstructor
@Tag(name = "Dealerships", description = "Dealership reference data and availability")
public class DealershipController {

    private final DealershipRepository dealershipRepository;
    private final AppointmentService appointmentService;

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "List all dealerships")
    public ResponseEntity<List<DealershipResponse>> listAll() {
        var list = dealershipRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(list);
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Get dealership by ID")
    public ResponseEntity<DealershipResponse> getById(@PathVariable Long id) {
        Dealership d = dealershipRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Dealership", id));
        return ResponseEntity.ok(toResponse(d));
    }

    @GetMapping("/{id}/availability")
    @Operation(summary = "Check availability at a dealership",
               description = "Returns available service bays and technicians for the given service type and desired start time")
    public ResponseEntity<AvailabilityResponse> checkAvailability(
            @PathVariable Long id,
            @RequestParam Long serviceTypeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime desiredStart) {
        return ResponseEntity.ok(appointmentService.checkAvailability(id, serviceTypeId, desiredStart));
    }

    private DealershipResponse toResponse(Dealership d) {
        return new DealershipResponse(
                d.getId(),
                d.getName(),
                d.getLocation(),
                d.getServiceBays().size(),
                d.getTechnicians().size()
        );
    }
}


