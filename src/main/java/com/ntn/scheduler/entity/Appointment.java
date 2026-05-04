package com.ntn.scheduler.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "appointments", indexes = {
        @Index(name = "idx_apt_bay_time", columnList = "service_bay_id, scheduled_start, scheduled_end"),
        @Index(name = "idx_apt_tech_time", columnList = "technician_id, scheduled_start, scheduled_end")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_type_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ServiceType serviceType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dealership_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Dealership dealership;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_bay_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ServiceBay serviceBay;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "technician_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Technician technician;

    @Column(name = "scheduled_start", nullable = false)
    private LocalDateTime scheduledStart;

    /** Customer-visible service completion time (= scheduledStart + durationMinutes). */
    @Column(name = "scheduled_end", nullable = false)
    private LocalDateTime scheduledEnd;

    /**
     * Bay and technician are blocked until this time (= scheduledEnd + bufferMinutes).
     * Used in all availability overlap queries so that buffer time is always respected.
     */
    @Column(name = "effective_end", nullable = false)
    private LocalDateTime effectiveEnd;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private AppointmentStatus status = AppointmentStatus.CONFIRMED;

    @Version
    private Long version;
}


