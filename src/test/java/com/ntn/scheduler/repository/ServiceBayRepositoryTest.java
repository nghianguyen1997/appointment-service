package com.ntn.scheduler.repository;

import com.ntn.scheduler.entity.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@Transactional
class ServiceBayRepositoryTest {

    @PersistenceContext EntityManager em;
    @Autowired ServiceBayRepository serviceBayRepository;

    private Dealership dealership;
    private ServiceBay bay1, bay2;
    private ServiceType serviceType;
    private Customer customer;
    private Vehicle vehicle;
    private Technician tech;

    private final LocalDateTime BASE = LocalDateTime.now().plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0);

    @BeforeEach
    void setUp() {
        dealership = em.merge(Dealership.builder().name("Test Garage").location("Somewhere").build());
        bay1 = em.merge(ServiceBay.builder().bayNumber("T1").dealership(dealership).build());
        bay2 = em.merge(ServiceBay.builder().bayNumber("T2").dealership(dealership).build());
        serviceType = em.merge(ServiceType.builder().name("Test Service Repo").durationMinutes(60).build());
        customer = em.merge(Customer.builder().name("Tester").email("tester.repo@test.com").build());
        vehicle = em.merge(Vehicle.builder().licensePlate("TST-REPO-001").make("Test").model("Car")
                .year(2000).customer(customer).build());
        tech = em.merge(Technician.builder().name("Tech One Repo").dealership(dealership)
                .qualifiedServiceTypes(List.of(serviceType)).build());
        em.flush();
    }

    @Test
    @DisplayName("findAvailableBays: returns all bays when none are booked")
    void findAvailableBays_noneBooked() {
        List<ServiceBay> available = serviceBayRepository.findAvailableBays(
                dealership.getId(), BASE, BASE.plusHours(1));
        assertThat(available).hasSize(2);
    }

    @Test
    @DisplayName("findAvailableBays: excludes bay with overlapping CONFIRMED appointment")
    void findAvailableBays_excludesOccupied() {
        Appointment booked = Appointment.builder()
                .customer(customer).vehicle(vehicle).serviceType(serviceType)
                .dealership(dealership).serviceBay(bay1).technician(tech)
                .scheduledStart(BASE).scheduledEnd(BASE.plusHours(1))
                .effectiveEnd(BASE.plusHours(1))   // no buffer for test service type
                .status(AppointmentStatus.CONFIRMED).build();
        em.merge(booked);
        em.flush();

        List<ServiceBay> available = serviceBayRepository.findAvailableBays(
                dealership.getId(), BASE, BASE.plusHours(1));

        assertThat(available).hasSize(1).extracting(ServiceBay::getBayNumber).containsExactly("T2");
    }

    @Test
    @DisplayName("findAvailableBays: does NOT exclude bay with CANCELLED appointment in time window")
    void findAvailableBays_cancelledDoesNotBlock() {
        Appointment cancelled = Appointment.builder()
                .customer(customer).vehicle(vehicle).serviceType(serviceType)
                .dealership(dealership).serviceBay(bay1).technician(tech)
                .scheduledStart(BASE).scheduledEnd(BASE.plusHours(1))
                .effectiveEnd(BASE.plusHours(1))
                .status(AppointmentStatus.CANCELLED).build();
        em.merge(cancelled);
        em.flush();

        List<ServiceBay> available = serviceBayRepository.findAvailableBays(
                dealership.getId(), BASE, BASE.plusHours(1));

        assertThat(available).hasSize(2);
    }

    @Test
    @DisplayName("findAvailableBays: adjacent non-overlapping window does not block bay")
    void findAvailableBays_adjacentWindowIsNotBlocked() {
        Appointment booked = Appointment.builder()
                .customer(customer).vehicle(vehicle).serviceType(serviceType)
                .dealership(dealership).serviceBay(bay1).technician(tech)
                .scheduledStart(BASE).scheduledEnd(BASE.plusHours(1))
                .effectiveEnd(BASE.plusHours(1))   // no buffer — effectiveEnd == scheduledEnd
                .status(AppointmentStatus.CONFIRMED).build();
        em.merge(booked);
        em.flush();

        // Request starts exactly when booked one ends — should NOT overlap
        List<ServiceBay> available = serviceBayRepository.findAvailableBays(
                dealership.getId(), BASE.plusHours(1), BASE.plusHours(2));

        assertThat(available).hasSize(2);
    }
}

