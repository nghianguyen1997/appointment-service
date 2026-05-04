package com.ntn.scheduler.repository;

import com.ntn.scheduler.entity.ServiceBay;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ServiceBayRepository extends JpaRepository<ServiceBay, Long> {

    List<ServiceBay> findByDealershipId(Long dealershipId);

    /**
     * Returns service bays at the given dealership that have NO confirmed appointment
     * overlapping the requested [start, end) window.
     * Uses effectiveEnd (= scheduledEnd + bufferMinutes) so buffer time is respected.
     */
    @Query("""
            SELECT sb FROM ServiceBay sb
            WHERE sb.dealership.id = :dealershipId
              AND sb.id NOT IN (
                  SELECT a.serviceBay.id FROM Appointment a
                  WHERE a.status = 'CONFIRMED'
                    AND a.scheduledStart < :end
                    AND a.effectiveEnd > :start
              )
            """)
    List<ServiceBay> findAvailableBays(
            @Param("dealershipId") Long dealershipId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    /**
     * Acquires an exclusive row-level lock (SELECT … FOR UPDATE) on the ServiceBay.
     * Used in bookAppointment() step 2: a competing transaction trying to book the
     * same bay will block here until this transaction commits or rolls back, after
     * which it re-verifies availability before proceeding.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sb FROM ServiceBay sb WHERE sb.id = :id")
    Optional<ServiceBay> lockById(@Param("id") Long id);
}


