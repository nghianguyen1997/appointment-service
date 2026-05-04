package com.ntn.scheduler.controller;

import com.ntn.scheduler.dto.AppointmentRequest;
import com.ntn.scheduler.dto.AppointmentResponse;
import com.ntn.scheduler.service.AppointmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/appointments")
@RequiredArgsConstructor
@Tag(name = "Appointments", description = "Appointment booking and management")
public class AppointmentController {

    private final AppointmentService appointmentService;

    @PostMapping
    @Operation(summary = "Book a new appointment",
               description = "Checks real-time bay and technician availability before confirming")
    public ResponseEntity<AppointmentResponse> book(@Valid @RequestBody AppointmentRequest request) {
        AppointmentResponse response = appointmentService.bookAppointment(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get appointment by ID")
    public ResponseEntity<AppointmentResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(appointmentService.getAppointment(id));
    }

    @GetMapping
    @Operation(summary = "List appointments",
               description = "Filter by customerId or dealershipId (optional). Returns all if no filter provided.")
    public ResponseEntity<List<AppointmentResponse>> list(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long dealershipId) {
        return ResponseEntity.ok(appointmentService.listAppointments(customerId, dealershipId));
    }

    @DeleteMapping("/{id}/cancel")
    @Operation(summary = "Cancel an appointment")
    public ResponseEntity<AppointmentResponse> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(appointmentService.cancelAppointment(id));
    }
}


