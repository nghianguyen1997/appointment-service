package com.ntn.scheduler.service;

import com.ntn.scheduler.dto.AppointmentRequest;
import com.ntn.scheduler.dto.AppointmentResponse;
import com.ntn.scheduler.entity.*;
import com.ntn.scheduler.exception.InvalidOperationException;
import com.ntn.scheduler.exception.NoAvailabilityException;
import com.ntn.scheduler.exception.ResourceNotFoundException;
import com.ntn.scheduler.repository.*;
import com.ntn.scheduler.service.impl.AppointmentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private ServiceTypeRepository serviceTypeRepository;
    @Mock private DealershipRepository dealershipRepository;
    @Mock private ServiceBayRepository serviceBayRepository;
    @Mock private TechnicianRepository technicianRepository;

    @InjectMocks
    private AppointmentServiceImpl service;

    private Customer customer;
    private Vehicle vehicle;
    private ServiceType serviceType;
    private Dealership dealership;
    private ServiceBay serviceBay;
    private Technician technician;
    private AppointmentRequest request;
    private LocalDateTime futureTime;

    @BeforeEach
    void setUp() {
        futureTime = LocalDateTime.now().plusDays(1);

        customer = Customer.builder().id(1L).name("John Smith").email("john@test.com").build();
        vehicle = Vehicle.builder().id(1L).licensePlate("TEST-001").make("Toyota")
                .model("Camry").year(2021).customer(customer).build();
        serviceType = ServiceType.builder().id(1L).name("Oil Change").durationMinutes(30).build();
        dealership = Dealership.builder().id(1L).name("Downtown AutoCare").location("123 Main St").build();
        serviceBay = ServiceBay.builder().id(1L).bayNumber("A1").dealership(dealership).build();
        technician = Technician.builder().id(1L).name("Alice Chen").dealership(dealership)
                .qualifiedServiceTypes(List.of(serviceType)).build();

        request = new AppointmentRequest(1L, 1L, 1L, 1L, futureTime);
    }

    // ── bookAppointment ────────────────────────────────────────────────────────

    @Test
    @DisplayName("bookAppointment: happy path creates CONFIRMED appointment (screen → lock → re-verify → save)")
    void bookAppointment_happyPath() {
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(serviceTypeRepository.findById(1L)).thenReturn(Optional.of(serviceType));
        when(dealershipRepository.findById(1L)).thenReturn(Optional.of(dealership));
        // Step 1 — pre-filter read (no lock)
        when(serviceBayRepository.findAvailableBays(eq(1L), any(), any())).thenReturn(List.of(serviceBay));
        when(technicianRepository.findAvailableTechnicians(eq(1L), eq(1L), any(), any())).thenReturn(List.of(technician));
        // Step 2 — PESSIMISTIC_WRITE lock on chosen resources
        when(serviceBayRepository.lockById(1L)).thenReturn(Optional.of(serviceBay));
        when(technicianRepository.lockById(1L)).thenReturn(Optional.of(technician));
        // Step 3 — re-verify under lock: confirm neither was grabbed by a concurrent transaction
        when(appointmentRepository.isBayOccupied(eq(1L), any(), any())).thenReturn(false);
        when(appointmentRepository.isTechnicianBusy(eq(1L), any(), any())).thenReturn(false);

        Appointment saved = Appointment.builder()
                .id(100L).customer(customer).vehicle(vehicle).serviceType(serviceType)
                .dealership(dealership).serviceBay(serviceBay).technician(technician)
                .scheduledStart(futureTime).scheduledEnd(futureTime.plusMinutes(30))
                .status(AppointmentStatus.CONFIRMED).build();
        when(appointmentRepository.save(any())).thenReturn(saved);

        AppointmentResponse response = service.bookAppointment(request);

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.status()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(response.serviceBayNumber()).isEqualTo("A1");
        assertThat(response.technicianName()).isEqualTo("Alice Chen");
        assertThat(response.scheduledEnd()).isEqualTo(futureTime.plusMinutes(30));
        // Step 4 — confirm the appointment was persisted exactly once
        verify(appointmentRepository).save(any(Appointment.class));
        // Locks were acquired on both chosen resources
        verify(serviceBayRepository).lockById(1L);
        verify(technicianRepository).lockById(1L);
        // Re-verify queries ran under the lock
        verify(appointmentRepository).isBayOccupied(eq(1L), any(), any());
        verify(appointmentRepository).isTechnicianBusy(eq(1L), any(), any());
    }

    @Test
    @DisplayName("bookAppointment: throws ResourceNotFoundException when customer not found")
    void bookAppointment_customerNotFound() {
        when(customerRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.bookAppointment(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Customer not found");
    }

    @Test
    @DisplayName("bookAppointment: throws ResourceNotFoundException when vehicle not found")
    void bookAppointment_vehicleNotFound() {
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(vehicleRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.bookAppointment(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Vehicle not found");
    }

    @Test
    @DisplayName("bookAppointment: throws InvalidOperationException when vehicle doesn't belong to customer")
    void bookAppointment_vehicleNotOwnedByCustomer() {
        Customer otherCustomer = Customer.builder().id(99L).name("Other").email("other@test.com").build();
        Vehicle otherVehicle = Vehicle.builder().id(1L).licensePlate("OTHER-001")
                .make("BMW").model("X5").year(2022).customer(otherCustomer).build();
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(otherVehicle));

        assertThatThrownBy(() -> service.bookAppointment(request))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Vehicle does not belong to the specified customer");
    }

    @Test
    @DisplayName("bookAppointment: throws NoAvailabilityException when no service bays available")
    void bookAppointment_noServiceBaysAvailable() {
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(serviceTypeRepository.findById(1L)).thenReturn(Optional.of(serviceType));
        when(dealershipRepository.findById(1L)).thenReturn(Optional.of(dealership));
        when(serviceBayRepository.findAvailableBays(eq(1L), any(), any())).thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> service.bookAppointment(request))
                .isInstanceOf(NoAvailabilityException.class)
                .hasMessageContaining("No service bays available");
    }

    @Test
    @DisplayName("bookAppointment: throws NoAvailabilityException when no qualified technicians available")
    void bookAppointment_noTechniciansAvailable() {
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(serviceTypeRepository.findById(1L)).thenReturn(Optional.of(serviceType));
        when(dealershipRepository.findById(1L)).thenReturn(Optional.of(dealership));
        when(serviceBayRepository.findAvailableBays(eq(1L), any(), any())).thenReturn(List.of(serviceBay));
        when(technicianRepository.findAvailableTechnicians(eq(1L), eq(1L), any(), any()))
                .thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> service.bookAppointment(request))
                .isInstanceOf(NoAvailabilityException.class)
                .hasMessageContaining("No qualified technicians available");
    }

    @Test
    @DisplayName("bookAppointment: bay taken between pre-filter and lock re-verify — throws NoAvailabilityException")
    void bookAppointment_bayTakenBetweenCheckAndLock() {
        // Simulates a competing transaction that committed between Step 1 (pre-filter read)
        // and Step 3 (re-verify under lock), grabbing the same bay.
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(serviceTypeRepository.findById(1L)).thenReturn(Optional.of(serviceType));
        when(dealershipRepository.findById(1L)).thenReturn(Optional.of(dealership));
        // Step 1: bay looked free
        when(serviceBayRepository.findAvailableBays(eq(1L), any(), any())).thenReturn(List.of(serviceBay));
        when(technicianRepository.findAvailableTechnicians(eq(1L), eq(1L), any(), any())).thenReturn(List.of(technician));
        // Step 2: lock acquired (no exception — the row exists)
        when(serviceBayRepository.lockById(1L)).thenReturn(Optional.of(serviceBay));
        when(technicianRepository.lockById(1L)).thenReturn(Optional.of(technician));
        // Step 3: re-verify reveals bay was booked by a competing transaction
        when(appointmentRepository.isBayOccupied(eq(1L), any(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.bookAppointment(request))
                .isInstanceOf(NoAvailabilityException.class)
                .hasMessageContaining("No service bays available");
        // Booking must NOT have been persisted
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("bookAppointment: technician taken between pre-filter and lock re-verify — throws NoAvailabilityException")
    void bookAppointment_technicianTakenBetweenCheckAndLock() {
        // Simulates a competing transaction that grabbed the last qualified technician
        // after our Step 1 read but before we completed Step 3 re-verify.
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(serviceTypeRepository.findById(1L)).thenReturn(Optional.of(serviceType));
        when(dealershipRepository.findById(1L)).thenReturn(Optional.of(dealership));
        // Step 1: tech looked free
        when(serviceBayRepository.findAvailableBays(eq(1L), any(), any())).thenReturn(List.of(serviceBay));
        when(technicianRepository.findAvailableTechnicians(eq(1L), eq(1L), any(), any())).thenReturn(List.of(technician));
        // Step 2: locks acquired
        when(serviceBayRepository.lockById(1L)).thenReturn(Optional.of(serviceBay));
        when(technicianRepository.lockById(1L)).thenReturn(Optional.of(technician));
        // Step 3: bay still free, but technician was grabbed by competing transaction
        when(appointmentRepository.isBayOccupied(eq(1L), any(), any())).thenReturn(false);
        when(appointmentRepository.isTechnicianBusy(eq(1L), any(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.bookAppointment(request))
                .isInstanceOf(NoAvailabilityException.class)
                .hasMessageContaining("No qualified technicians available");
        // Booking must NOT have been persisted
        verify(appointmentRepository, never()).save(any());
    }

    // ── cancelAppointment ─────────────────────────────────────────────────────

    @Test
    @DisplayName("cancelAppointment: successfully cancels a CONFIRMED appointment")
    void cancelAppointment_success() {
        Appointment confirmed = Appointment.builder()
                .id(1L).customer(customer).vehicle(vehicle).serviceType(serviceType)
                .dealership(dealership).serviceBay(serviceBay).technician(technician)
                .scheduledStart(futureTime).scheduledEnd(futureTime.plusMinutes(30))
                .status(AppointmentStatus.CONFIRMED).build();

        Appointment cancelled = Appointment.builder()
                .id(1L).customer(customer).vehicle(vehicle).serviceType(serviceType)
                .dealership(dealership).serviceBay(serviceBay).technician(technician)
                .scheduledStart(futureTime).scheduledEnd(futureTime.plusMinutes(30))
                .status(AppointmentStatus.CANCELLED).build();

        when(appointmentRepository.findById(1L)).thenReturn(Optional.of(confirmed));
        when(appointmentRepository.save(any())).thenReturn(cancelled);

        AppointmentResponse response = service.cancelAppointment(1L);

        assertThat(response.status()).isEqualTo(AppointmentStatus.CANCELLED);
    }

    @Test
    @DisplayName("cancelAppointment: throws InvalidOperationException if already cancelled")
    void cancelAppointment_alreadyCancelled() {
        Appointment cancelled = Appointment.builder()
                .id(1L).customer(customer).vehicle(vehicle).serviceType(serviceType)
                .dealership(dealership).serviceBay(serviceBay).technician(technician)
                .scheduledStart(futureTime).scheduledEnd(futureTime.plusMinutes(30))
                .status(AppointmentStatus.CANCELLED).build();

        when(appointmentRepository.findById(1L)).thenReturn(Optional.of(cancelled));

        assertThatThrownBy(() -> service.cancelAppointment(1L))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("already cancelled");
    }

    @Test
    @DisplayName("cancelAppointment: throws InvalidOperationException if already completed")
    void cancelAppointment_alreadyCompleted() {
        Appointment completed = Appointment.builder()
                .id(1L).customer(customer).vehicle(vehicle).serviceType(serviceType)
                .dealership(dealership).serviceBay(serviceBay).technician(technician)
                .scheduledStart(futureTime).scheduledEnd(futureTime.plusMinutes(30))
                .status(AppointmentStatus.COMPLETED).build();

        when(appointmentRepository.findById(1L)).thenReturn(Optional.of(completed));

        assertThatThrownBy(() -> service.cancelAppointment(1L))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Cannot cancel a completed appointment");
    }

    // ── checkAvailability ─────────────────────────────────────────────────────

    @Test
    @DisplayName("checkAvailability: returns available=true when both bay and technician are free")
    void checkAvailability_available() {
        when(dealershipRepository.findById(1L)).thenReturn(Optional.of(dealership));
        when(serviceTypeRepository.findById(1L)).thenReturn(Optional.of(serviceType));
        when(serviceBayRepository.findAvailableBays(eq(1L), any(), any())).thenReturn(List.of(serviceBay));
        when(technicianRepository.findAvailableTechnicians(eq(1L), eq(1L), any(), any())).thenReturn(List.of(technician));

        var response = service.checkAvailability(1L, 1L, futureTime);

        assertThat(response.available()).isTrue();
        assertThat(response.availableBays()).isEqualTo(1);
        assertThat(response.availableTechnicians()).isEqualTo(1);
    }

    @Test
    @DisplayName("checkAvailability: returns available=false when no bays free")
    void checkAvailability_noBaysFree() {
        when(dealershipRepository.findById(1L)).thenReturn(Optional.of(dealership));
        when(serviceTypeRepository.findById(1L)).thenReturn(Optional.of(serviceType));
        when(serviceBayRepository.findAvailableBays(eq(1L), any(), any())).thenReturn(Collections.emptyList());
        when(technicianRepository.findAvailableTechnicians(eq(1L), eq(1L), any(), any())).thenReturn(List.of(technician));

        var response = service.checkAvailability(1L, 1L, futureTime);

        assertThat(response.available()).isFalse();
        assertThat(response.availableBays()).isZero();
    }
}


