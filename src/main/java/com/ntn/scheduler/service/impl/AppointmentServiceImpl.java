package com.ntn.scheduler.service.impl;

import com.ntn.scheduler.dto.AppointmentRequest;
import com.ntn.scheduler.dto.AppointmentResponse;
import com.ntn.scheduler.dto.AvailabilityResponse;
import com.ntn.scheduler.entity.*;
import com.ntn.scheduler.exception.InvalidOperationException;
import com.ntn.scheduler.exception.NoAvailabilityException;
import com.ntn.scheduler.exception.ResourceNotFoundException;
import com.ntn.scheduler.repository.*;
import com.ntn.scheduler.service.AppointmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AppointmentServiceImpl implements AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final CustomerRepository customerRepository;
    private final VehicleRepository vehicleRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final DealershipRepository dealershipRepository;
    private final ServiceBayRepository serviceBayRepository;
    private final TechnicianRepository technicianRepository;

    @Override
    @Transactional(timeout = 5) // prevent indefinite lock-wait under heavy contention
    public AppointmentResponse bookAppointment(AppointmentRequest request) {
        log.info("Booking appointment: customerId={}, vehicleId={}, serviceTypeId={}, dealershipId={}, start={}",
                request.customerId(), request.vehicleId(),
                request.serviceTypeId(), request.dealershipId(),
                request.desiredStartTime());

        var customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> ResourceNotFoundException.of("Customer", request.customerId()));

        var vehicle = vehicleRepository.findById(request.vehicleId())
                .orElseThrow(() -> ResourceNotFoundException.of("Vehicle", request.vehicleId()));

        if (!vehicle.getCustomer().getId().equals(customer.getId())) {
            throw new InvalidOperationException("Vehicle does not belong to the specified customer");
        }

        var serviceType = serviceTypeRepository.findById(request.serviceTypeId())
                .orElseThrow(() -> ResourceNotFoundException.of("ServiceType", request.serviceTypeId()));

        var dealership = dealershipRepository.findById(request.dealershipId())
                .orElseThrow(() -> ResourceNotFoundException.of("Dealership", request.dealershipId()));

        var start = request.desiredStartTime();
        var end = start.plusMinutes(serviceType.getDurationMinutes());
        // effectiveEnd blocks the bay and technician through the buffer period
        var effectiveEnd = end.plusMinutes(serviceType.getBufferMinutes());

        // ── STEP 1: Optimistic screen — quick read, no locks yet ──────────────
        // Finds candidates without locking so read-only callers (checkAvailability)
        // are never blocked.
        var availableBays = serviceBayRepository.findAvailableBays(dealership.getId(), start, effectiveEnd);
        if (availableBays.isEmpty()) {
            log.warn("No service bays available at dealership {} for [{}, {}]", dealership.getId(), start, end);
            throw new NoAvailabilityException(
                    "No service bays available at %s for the requested time slot %s – %s"
                            .formatted(dealership.getName(), start, end));
        }

        var availableTechnicians = technicianRepository.findAvailableTechnicians(
                dealership.getId(), serviceType.getId(), start, effectiveEnd);
        if (availableTechnicians.isEmpty()) {
            log.warn("No qualified technicians available at dealership {} for serviceType {} [{}, {}]",
                    dealership.getId(), serviceType.getId(), start, end);
            throw new NoAvailabilityException(
                    "No qualified technicians available at %s for service '%s' at the requested time slot %s – %s"
                            .formatted(dealership.getName(), serviceType.getName(), start, end));
        }

        // ── STEP 2: Acquire PESSIMISTIC_WRITE locks on chosen resources ───────
        // SELECT … FOR UPDATE on the ServiceBay and Technician rows.
        // A concurrent transaction trying to book the same resources will block
        // here until this transaction commits or rolls back, then re-check below.
        var candidateBayId       = availableBays.getFirst().getId();
        var candidateTechnicianId = availableTechnicians.getFirst().getId();

        var assignedBay = serviceBayRepository.lockById(candidateBayId)
                .orElseThrow(() -> ResourceNotFoundException.of("ServiceBay", candidateBayId));

        var assignedTechnician = technicianRepository.lockById(candidateTechnicianId)
                .orElseThrow(() -> ResourceNotFoundException.of("Technician", candidateTechnicianId));

        // ── STEP 3: Re-verify availability UNDER the lock ─────────────────────
        // The first screen (step 1) may have been stale if another transaction
        // committed between step 1 and step 2. This authoritative check runs
        // while the rows are locked, so no concurrent insert can sneak in.
        if (appointmentRepository.isBayOccupied(assignedBay.getId(), start, effectiveEnd)) {
            log.warn("Bay {} was taken between availability check and lock acquisition — dealership={}, [{},{}]",
                    assignedBay.getBayNumber(), dealership.getId(), start, effectiveEnd);
            throw new NoAvailabilityException(
                    "No service bays available at %s for the requested time slot %s – %s"
                            .formatted(dealership.getName(), start, end));
        }

        if (appointmentRepository.isTechnicianBusy(assignedTechnician.getId(), start, effectiveEnd)) {
            log.warn("Technician {} was taken between availability check and lock acquisition — dealership={}, [{},{}]",
                    assignedTechnician.getName(), dealership.getId(), start, effectiveEnd);
            throw new NoAvailabilityException(
                    "No qualified technicians available at %s for service '%s' at the requested time slot %s – %s"
                            .formatted(dealership.getName(), serviceType.getName(), start, end));
        }

        // ── STEP 4: Safe to insert — no double-booking possible ───────────────
        var appointment = Appointment.builder()
                .customer(customer)
                .vehicle(vehicle)
                .serviceType(serviceType)
                .dealership(dealership)
                .serviceBay(assignedBay)
                .technician(assignedTechnician)
                .scheduledStart(start)
                .scheduledEnd(end)
                .effectiveEnd(effectiveEnd)
                .status(AppointmentStatus.CONFIRMED)
                .build();

        appointment = appointmentRepository.save(appointment);
        log.info("Appointment confirmed: id={}, bay={}, technician={}, start={}, end={}",
                appointment.getId(), assignedBay.getBayNumber(),
                assignedTechnician.getName(), start, end);

        return toResponse(appointment);
    }

    @Override
    @Transactional(readOnly = true)
    public AppointmentResponse getAppointment(Long id) {
        var appointment = appointmentRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Appointment", id));
        return toResponse(appointment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse> listAppointments(Long customerId, Long dealershipId) {
        List<Appointment> appointments;
        if (customerId != null) {
            appointments = appointmentRepository.findByCustomerId(customerId);
        } else if (dealershipId != null) {
            appointments = appointmentRepository.findByDealershipIdAndStatus(
                    dealershipId, AppointmentStatus.CONFIRMED);
        } else {
            appointments = appointmentRepository.findAll();
        }
        return appointments.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public AppointmentResponse cancelAppointment(Long id) {
        var appointment = appointmentRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Appointment", id));

        // Java 21 switch expression — compiler warns if a new status is added but not handled
        switch (appointment.getStatus()) {
            case CANCELLED -> throw new InvalidOperationException("Appointment is already cancelled");
            case COMPLETED -> throw new InvalidOperationException("Cannot cancel a completed appointment");
            default -> { /* proceed to cancel */ }
        }

        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointment = appointmentRepository.save(appointment);
        log.info("Appointment cancelled: id={}", id);
        return toResponse(appointment);
    }

    @Override
    @Transactional(readOnly = true)
    public AvailabilityResponse checkAvailability(Long dealershipId, Long serviceTypeId, LocalDateTime desiredStart) {
        var dealership = dealershipRepository.findById(dealershipId)
                .orElseThrow(() -> ResourceNotFoundException.of("Dealership", dealershipId));

        var serviceType = serviceTypeRepository.findById(serviceTypeId)
                .orElseThrow(() -> ResourceNotFoundException.of("ServiceType", serviceTypeId));

        var end = desiredStart.plusMinutes(serviceType.getDurationMinutes());
        var effectiveEnd = end.plusMinutes(serviceType.getBufferMinutes());

        var availableBays = serviceBayRepository.findAvailableBays(dealershipId, desiredStart, effectiveEnd);
        var availableTechs = technicianRepository.findAvailableTechnicians(
                dealershipId, serviceTypeId, desiredStart, effectiveEnd);

        return new AvailabilityResponse(
                dealershipId,
                dealership.getName(),
                serviceTypeId,
                serviceType.getName(),
                serviceType.getDurationMinutes(),
                serviceType.getBufferMinutes(),
                desiredStart,
                end,
                effectiveEnd,
                !availableBays.isEmpty() && !availableTechs.isEmpty(),
                availableBays.size(),
                availableTechs.size(),
                availableBays.stream().map(ServiceBay::getBayNumber).toList(),
                availableTechs.stream().map(Technician::getName).toList()
        );
    }

    @Override
    @Transactional
    public int expireStaleAppointments(int graceMinutes) {
        var cutoff = LocalDateTime.now().minusMinutes(graceMinutes);
        int count = appointmentRepository.expireStaleAppointments(cutoff);
        if (count > 0) {
            log.info("Auto-expired {} stale CONFIRMED appointment(s) with scheduledStart before {}", count, cutoff);
        }
        return count;
    }

    // ── Mapper ──────────────────────────────────────────────────────────────────

    private AppointmentResponse toResponse(Appointment a) {
        return new AppointmentResponse(
                a.getId(),
                a.getCustomer().getId(),
                a.getCustomer().getName(),
                a.getVehicle().getId(),
                a.getVehicle().getLicensePlate(),
                "%d %s %s".formatted(a.getVehicle().getYear(), a.getVehicle().getMake(), a.getVehicle().getModel()),
                a.getServiceType().getId(),
                a.getServiceType().getName(),
                a.getDealership().getId(),
                a.getDealership().getName(),
                a.getServiceBay().getId(),
                a.getServiceBay().getBayNumber(),
                a.getTechnician().getId(),
                a.getTechnician().getName(),
                a.getScheduledStart(),
                a.getScheduledEnd(),
                a.getEffectiveEnd(),
                a.getStatus()
        );
    }
}

