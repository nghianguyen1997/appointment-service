package com.ntn.scheduler.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntn.scheduler.dto.AppointmentRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AppointmentControllerIT {

    @Autowired MockMvc mockMvc;

    // Create ObjectMapper directly — avoids dependency on bean availability in test context
    private final ObjectMapper objectMapper = new ObjectMapper()
            .findAndRegisterModules();  // registers JavaTimeModule for LocalDateTime support

    // Seeded IDs (from DataSeeder): customer=1, vehicle=1, serviceType=1(OilChange,30min),
    // dealership=1, technicianId=1(Alice), bayId=1(A1)

    @Test
    @DisplayName("GET /api/service-types — returns seeded service types")
    void listServiceTypes() throws Exception {
        mockMvc.perform(get("/api/service-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(4))))
                .andExpect(jsonPath("$[0].name", notNullValue()));
    }

    @Test
    @DisplayName("GET /api/dealerships — returns seeded dealerships")
    void listDealerships() throws Exception {
        mockMvc.perform(get("/api/dealerships"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name", is("Downtown AutoCare")));
    }

    @Test
    @DisplayName("POST /api/appointments — successfully books an appointment")
    void bookAppointment_success() throws Exception {
        AppointmentRequest req = new AppointmentRequest(
                1L, 1L, 1L, 1L,
                LocalDateTime.now().plusDays(3).withHour(10).withMinute(0).withSecond(0).withNano(0));

        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.status", is("CONFIRMED")))
                .andExpect(jsonPath("$.serviceBayNumber", notNullValue()))
                .andExpect(jsonPath("$.technicianName", notNullValue()))
                .andExpect(jsonPath("$.customerName", is("John Smith")));
    }

    @Test
    @DisplayName("POST /api/appointments — returns 409 when all qualified technicians are taken")
    void bookAppointment_noAvailability() throws Exception {
        LocalDateTime slot = LocalDateTime.now().plusDays(3).withHour(14).withMinute(0).withSecond(0).withNano(0);
        AppointmentRequest req = new AppointmentRequest(1L, 1L, 1L, 1L, slot);

        // Booking 1: customer1/vehicle1 → Alice assigned
        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        // Booking 2: customer2/vehicle3 → Bob assigned (last qualified tech)
        AppointmentRequest req2 = new AppointmentRequest(2L, 3L, 1L, 1L, slot);
        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isCreated());

        // Booking 3: no qualified technician left (Carol does brake/full only) → 409
        AppointmentRequest req3 = new AppointmentRequest(3L, 4L, 1L, 1L, slot);
        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req3)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("technician")));
    }

    @Test
    @DisplayName("POST /api/appointments — returns 400 when request is invalid")
    void bookAppointment_validationFailure() throws Exception {
        // Missing required fields
        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors", notNullValue()));
    }

    @Test
    @DisplayName("GET /api/appointments/{id} — returns 404 for unknown appointment")
    void getAppointment_notFound() throws Exception {
        mockMvc.perform(get("/api/appointments/9999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("DELETE /api/appointments/{id}/cancel — cancels a confirmed appointment")
    void cancelAppointment_success() throws Exception {
        // First book
        AppointmentRequest req = new AppointmentRequest(
                1L, 1L, 1L, 1L,
                LocalDateTime.now().plusDays(5).withHour(11).withMinute(0).withSecond(0).withNano(0));

        MvcResult created = mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(delete("/api/appointments/" + id + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CANCELLED")));
    }

    @Test
    @DisplayName("GET /api/dealerships/{id}/availability — checks availability correctly")
    void checkAvailability() throws Exception {
        String desiredStart = LocalDateTime.now().plusDays(4).withHour(9).withMinute(0).withSecond(0).withNano(0).toString();

        mockMvc.perform(get("/api/dealerships/1/availability")
                        .param("serviceTypeId", "1")
                        .param("desiredStart", desiredStart))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available", is(true)))
                .andExpect(jsonPath("$.availableBays", greaterThan(0)))
                .andExpect(jsonPath("$.availableTechnicians", greaterThan(0)));
    }

    @Test
    @DisplayName("Concurrent bookings for last qualified technician slot — pessimistic lock ensures exactly one succeeds")
    void concurrentBooking_lastTechnicianSlot_onlyOneSucceeds() throws Exception {
        LocalDateTime slot = LocalDateTime.now().plusDays(9)
                .withHour(10).withMinute(0).withSecond(0).withNano(0);

        // Pre-book Alice (first qualified tech for Oil Change) — leaves only Bob for this slot
        AppointmentRequest preBook = new AppointmentRequest(1L, 1L, 1L, 1L, slot);
        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(preBook)))
                .andExpect(status().isCreated());

        // Two threads simultaneously race to book the last available tech (Bob) at the same slot.
        // Without pessimistic locking both would read Bob as free and double-book him.
        // With PESSIMISTIC_WRITE: one blocks on the lock, then re-verifies → 409.
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go    = new CountDownLatch(1);
        AtomicInteger successCount  = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);

        long[][] candidates = {{2L, 3L}, {3L, 4L}}; // {customerId, vehicleId}
        for (long[] pair : candidates) {
            pool.submit(() -> {
                try {
                    ready.countDown();
                    go.await();
                    AppointmentRequest req = new AppointmentRequest(pair[0], pair[1], 1L, 1L, slot);
                    MvcResult result = mockMvc.perform(post("/api/appointments")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(req)))
                            .andReturn();
                    int status = result.getResponse().getStatus();
                    if (status == 201) successCount.incrementAndGet();
                    else if (status == 409) conflictCount.incrementAndGet();
                } catch (Exception ignored) { /* propagated as count mismatch */ }
            });
        }

        ready.await();
        go.countDown(); // release both threads at the same instant
        pool.shutdown();
        assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();

        // Pessimistic locking guarantee: no double-booking —
        // exactly 1 booking committed, exactly 1 rejected with 409
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(conflictCount.get()).isEqualTo(1);
    }
}
