package com.ntn.scheduler.service;

import com.ntn.scheduler.entity.*;
import com.ntn.scheduler.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for the auto-expiry logic: CONFIRMED appointments whose scheduledStart
 * is in the past (beyond the grace period) are transitioned to EXPIRED.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@Transactional
class AppointmentExpiryTest {

    @PersistenceContext EntityManager em;
    @Autowired AppointmentService appointmentService;
    @Autowired AppointmentRepository appointmentRepository;

    private Dealership dealership;
    private ServiceType serviceType;
    private ServiceBay bay;
    private Technician tech;
    private Customer customer;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        dealership  = em.merge(Dealership.builder().name("Expiry Garage").location("Test Street").build());
        serviceType = em.merge(ServiceType.builder().name("Expiry Service").durationMinutes(30).build());
        bay         = em.merge(ServiceBay.builder().bayNumber("E1").dealership(dealership).build());
        tech        = em.merge(Technician.builder().name("Expiry Tech").dealership(dealership)
                        .qualifiedServiceTypes(List.of(serviceType)).build());
        customer    = em.merge(Customer.builder().name("Expiry Customer").email("expiry@test.com").build());
        vehicle     = em.merge(Vehicle.builder().licensePlate("EXP-001").make("X").model("X")
                        .year(2020).customer(customer).build());
        em.flush();
    }

    private Appointment saveAppointment(LocalDateTime start, AppointmentStatus status) {
        LocalDateTime end = start.plusMinutes(30);
        return em.merge(Appointment.builder()
                .customer(customer).vehicle(vehicle).serviceType(serviceType)
                .dealership(dealership).serviceBay(bay).technician(tech)
                .scheduledStart(start).scheduledEnd(end).effectiveEnd(end)
                .status(status).build());
    }

    @Test
    @DisplayName("expireStale: CONFIRMED past-grace appointment is set to EXPIRED")
    void expireStale_expiresPastAppointment() {
        // scheduledStart 2 hours ago — well past any grace period
        Appointment past = saveAppointment(LocalDateTime.now().minusHours(2), AppointmentStatus.CONFIRMED);
        em.flush();

        int count = appointmentService.expireStaleAppointments(30); // 30-min grace

        assertThat(count).isEqualTo(1);
        Appointment updated = appointmentRepository.findById(past.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(AppointmentStatus.EXPIRED);
    }

    @Test
    @DisplayName("expireStale: future appointment is NOT expired")
    void expireStale_doesNotExpireFutureAppointment() {
        Appointment future = saveAppointment(LocalDateTime.now().plusHours(1), AppointmentStatus.CONFIRMED);
        em.flush();

        int count = appointmentService.expireStaleAppointments(30);

        assertThat(count).isZero();
        Appointment unchanged = appointmentRepository.findById(future.getId()).orElseThrow();
        assertThat(unchanged.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
    }

    @Test
    @DisplayName("expireStale: appointment within grace period is NOT expired")
    void expireStale_respectsGracePeriod() {
        // scheduledStart 10 minutes ago — within the 30-min grace window
        saveAppointment(LocalDateTime.now().minusMinutes(10), AppointmentStatus.CONFIRMED);
        em.flush();

        int count = appointmentService.expireStaleAppointments(30);

        assertThat(count).isZero();
    }

    @Test
    @DisplayName("expireStale: already CANCELLED appointment is NOT touched")
    void expireStale_doesNotTouchCancelledAppointment() {
        saveAppointment(LocalDateTime.now().minusHours(2), AppointmentStatus.CANCELLED);
        em.flush();

        int count = appointmentService.expireStaleAppointments(30);

        assertThat(count).isZero();
    }

    @Test
    @DisplayName("expireStale: expired appointment frees bay for new booking")
    void expireStale_freedSlotIsAvailableAfterExpiry() {
        // Past appointment blocks bay E1
        saveAppointment(LocalDateTime.now().minusHours(2), AppointmentStatus.CONFIRMED);
        em.flush();

        // Expiry frees the slot
        appointmentService.expireStaleAppointments(30);
        em.flush();

        // The bay should no longer be occupied for that (past) window
        boolean stillOccupied = appointmentRepository.isBayOccupied(
                bay.getId(),
                LocalDateTime.now().minusHours(2),
                LocalDateTime.now().minusHours(2).plusMinutes(30));

        assertThat(stillOccupied).isFalse();
    }
}

