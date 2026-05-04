package com.ntn.scheduler.service;

import com.ntn.scheduler.dto.AppointmentRequest;
import com.ntn.scheduler.dto.AppointmentResponse;
import com.ntn.scheduler.dto.AvailabilityResponse;

import java.time.LocalDateTime;
import java.util.List;

public interface AppointmentService {

    /**
     * Book a new appointment. Checks real-time availability of both a ServiceBay
     * and a qualified Technician for the full service duration before confirming.
     *
     * @param request booking details
     * @return confirmed appointment
     * @throws com.ntn.scheduler.exception.NoAvailabilityException if no bay or technician is free
     */
    AppointmentResponse bookAppointment(AppointmentRequest request);

    AppointmentResponse getAppointment(Long id);

    List<AppointmentResponse> listAppointments(Long customerId, Long dealershipId);

    AppointmentResponse cancelAppointment(Long id);

    AvailabilityResponse checkAvailability(Long dealershipId, Long serviceTypeId, LocalDateTime desiredStart);

    /**
     * Expire all CONFIRMED appointments whose scheduledStart is older than
     * (now - graceMinutes). Returns the number of appointments expired.
     */
    int expireStaleAppointments(int graceMinutes);
}


