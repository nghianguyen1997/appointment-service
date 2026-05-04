package com.ntn.scheduler.scheduler;

import com.ntn.scheduler.service.AppointmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled task that auto-expires CONFIRMED appointments that were never
 * attended (no-shows). Runs every 15 minutes by default.
 *
 * Controlled by:
 *   scheduler.autocancel.enabled=true/false
 *   scheduler.autocancel.grace-minutes=30
 */
@Component
@ConditionalOnProperty(name = "scheduler.autocancel.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class AppointmentExpiryTask {

    private final AppointmentService appointmentService;

    @Value("${scheduler.autocancel.grace-minutes:30}")
    private int graceMinutes;

    /**
     * Runs every 15 minutes. Expires CONFIRMED appointments whose scheduledStart
     * is more than graceMinutes in the past.
     *
     * Example: grace = 30 min
     *   A 10:00 appointment is eligible for expiry at 10:30.
     *   This task fires at 10:15 and 10:30 — it will catch it on the 10:30 run.
     */
    @Scheduled(fixedRateString = "${scheduler.autocancel.fixed-rate-ms:900000}") // default 15 min
    public void expireStaleAppointments() {
        log.debug("Running appointment expiry check (grace={}min)...", graceMinutes);
        int expired = appointmentService.expireStaleAppointments(graceMinutes);
        if (expired > 0) {
            log.info("Appointment expiry task: expired {} appointment(s)", expired);
        }
    }
}

