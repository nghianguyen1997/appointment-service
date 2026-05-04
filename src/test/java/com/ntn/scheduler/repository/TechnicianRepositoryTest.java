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
class TechnicianRepositoryTest {

    @PersistenceContext EntityManager em;
    @Autowired TechnicianRepository technicianRepository;

    private Dealership dealership;
    private ServiceType oilChange, brakeService;
    private Technician alice, bob;
    private Customer customer;
    private Vehicle vehicle;
    private ServiceBay bay;

    private final LocalDateTime BASE = LocalDateTime.now().plusDays(1).withHour(10).withMinute(0).withSecond(0).withNano(0);

    @BeforeEach
    void setUp() {
        dealership  = em.merge(Dealership.builder().name("Repo Garage").location("Repo Street").build());
        oilChange   = em.merge(ServiceType.builder().name("Oil Change Repo").durationMinutes(30).build());
        brakeService= em.merge(ServiceType.builder().name("Brake Service Repo").durationMinutes(90).build());
        alice = em.merge(Technician.builder().name("Alice Repo").dealership(dealership)
                .qualifiedServiceTypes(List.of(oilChange, brakeService)).build());
        bob   = em.merge(Technician.builder().name("Bob Repo").dealership(dealership)
                .qualifiedServiceTypes(List.of(oilChange)).build());
        customer = em.merge(Customer.builder().name("Cust Repo").email("cust.repo.tech@test.com").build());
        vehicle  = em.merge(Vehicle.builder().licensePlate("REPO-TECH-001").make("R").model("R").year(2000).customer(customer).build());
        bay      = em.merge(ServiceBay.builder().bayNumber("R1").dealership(dealership).build());
        em.flush();
    }

    @Test
    @DisplayName("findAvailableTechnicians: returns only technicians qualified for the service type")
    void findAvailableTechnicians_qualificationFilter() {
        List<Technician> result = technicianRepository.findAvailableTechnicians(
                dealership.getId(), brakeService.getId(), BASE, BASE.plusHours(1));

        assertThat(result).hasSize(1).extracting(Technician::getName).containsExactly("Alice Repo");
    }

    @Test
    @DisplayName("findAvailableTechnicians: excludes technician with overlapping booking")
    void findAvailableTechnicians_excludesBusy() {
        Appointment booked = Appointment.builder()
                .customer(customer).vehicle(vehicle).serviceType(oilChange)
                .dealership(dealership).serviceBay(bay).technician(alice)
                .scheduledStart(BASE).scheduledEnd(BASE.plusMinutes(30))
                .effectiveEnd(BASE.plusMinutes(30))   // no buffer for test service type
                .status(AppointmentStatus.CONFIRMED).build();
        em.merge(booked);
        em.flush();

        List<Technician> result = technicianRepository.findAvailableTechnicians(
                dealership.getId(), oilChange.getId(), BASE, BASE.plusMinutes(30));

        assertThat(result).hasSize(1).extracting(Technician::getName).containsExactly("Bob Repo");
    }

    @Test
    @DisplayName("findAvailableTechnicians: both available when no conflicting bookings")
    void findAvailableTechnicians_bothAvailable() {
        List<Technician> result = technicianRepository.findAvailableTechnicians(
                dealership.getId(), oilChange.getId(), BASE, BASE.plusMinutes(30));

        assertThat(result).hasSize(2);
    }
}

