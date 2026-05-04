package com.ntn.scheduler.repository;

import com.ntn.scheduler.entity.Technician;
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
public interface TechnicianRepository extends JpaRepository<Technician, Long> {

    List<Technician> findByDealershipId(Long dealershipId);

    /**
     * Returns technicians at the dealership who are qualified for the given service type
     * AND have no confirmed appointment overlapping [start, end).
     * Uses effectiveEnd (= scheduledEnd + bufferMinutes) so buffer time is respected.
     */
    @Query("""
            SELECT t FROM Technician t
            JOIN t.qualifiedServiceTypes st
            WHERE t.dealership.id = :dealershipId
              AND st.id = :serviceTypeId
              AND t.id NOT IN (
                  SELECT a.technician.id FROM Appointment a
                  WHERE a.status = 'CONFIRMED'
                    AND a.scheduledStart < :end
                    AND a.effectiveEnd > :start
              )
            """)
    List<Technician> findAvailableTechnicians(
            @Param("dealershipId") Long dealershipId,
            @Param("serviceTypeId") Long serviceTypeId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    /**
     * Acquires an exclusive row-level lock (SELECT … FOR UPDATE) on the Technician.
     * Used in bookAppointment() step 2: a competing transaction trying to book the
     * same technician will block here until this transaction commits or rolls back,
     * after which it re-verifies availability before proceeding.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Technician t WHERE t.id = :id")
    Optional<Technician> lockById(@Param("id") Long id);
}


