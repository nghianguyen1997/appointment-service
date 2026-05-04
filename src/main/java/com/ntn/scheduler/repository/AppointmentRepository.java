package com.ntn.scheduler.repository;

import com.ntn.scheduler.entity.Appointment;
import com.ntn.scheduler.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    List<Appointment> findByCustomerId(Long customerId);

    List<Appointment> findByDealershipIdAndStatus(Long dealershipId, AppointmentStatus status);

    /**
     * Check if a bay is occupied during [start, end) — respects buffer time via effectiveEnd.
     */
    @Query("""
            SELECT COUNT(a) > 0 FROM Appointment a
            WHERE a.serviceBay.id = :bayId
              AND a.status = 'CONFIRMED'
              AND a.scheduledStart < :end
              AND a.effectiveEnd > :start
            """)
    boolean isBayOccupied(
            @Param("bayId") Long bayId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    /**
     * Check if a technician is busy during [start, end) — respects buffer time via effectiveEnd.
     */
    @Query("""
            SELECT COUNT(a) > 0 FROM Appointment a
            WHERE a.technician.id = :technicianId
              AND a.status = 'CONFIRMED'
              AND a.scheduledStart < :end
              AND a.effectiveEnd > :start
            """)
    boolean isTechnicianBusy(
            @Param("technicianId") Long technicianId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    /**
     * Find CONFIRMED appointments whose scheduledStart is before the given cutoff
     * (i.e., the grace period has passed and the customer is a no-show).
     */
    @Query("""
            SELECT a FROM Appointment a
            WHERE a.status = 'CONFIRMED'
              AND a.scheduledStart < :cutoff
            """)
    List<Appointment> findStaleConfirmed(@Param("cutoff") LocalDateTime cutoff);

    /**
     * Bulk-expire stale appointments in a single UPDATE — more efficient than
     * loading entities one-by-one when large numbers need expiring.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Appointment a
            SET a.status = 'EXPIRED'
            WHERE a.status = 'CONFIRMED'
              AND a.scheduledStart < :cutoff
            """)
    int expireStaleAppointments(@Param("cutoff") LocalDateTime cutoff);
}
