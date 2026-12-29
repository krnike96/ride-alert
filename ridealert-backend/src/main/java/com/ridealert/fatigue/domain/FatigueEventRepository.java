package com.ridealert.fatigue.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FatigueEventRepository extends JpaRepository<FatigueEvent, UUID> {

    Optional<FatigueEvent> findByCompanyIdAndClientEventId(UUID companyId, UUID clientEventId);

    @Query("""
            SELECT COUNT(e)
              FROM FatigueEvent e
             WHERE e.companyId = :companyId
               AND e.eventTimestamp >= :from
               AND e.eventTimestamp < :to
               AND e.fatigueLevel IN :levels
            """)
    long countByCompanyAndLevelsInRange(
            @Param("companyId") UUID companyId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("levels") Collection<FatigueLevel> levels
    );

    @Query("""
            SELECT e
              FROM FatigueEvent e
             WHERE e.companyId = :companyId
               AND e.eventTimestamp >= :from
               AND e.eventTimestamp < :to
               AND e.fatigueLevel IN :levels
             ORDER BY e.eventTimestamp DESC
            """)
    Page<FatigueEvent> findIncidentsInRange(
            @Param("companyId") UUID companyId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("levels") Collection<FatigueLevel> levels,
            Pageable pageable
    );

    @Query("""
            SELECT e
              FROM FatigueEvent e
              JOIN Trip t ON e.tripId = t.id
             WHERE e.companyId = :companyId
               AND t.driverId = :driverId
               AND e.eventTimestamp >= :from
               AND e.eventTimestamp < :to
             ORDER BY e.eventTimestamp ASC
            """)
    List<FatigueEvent> findDriverEventsInRange(
            @Param("companyId") UUID companyId,
            @Param("driverId") UUID driverId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable
    );

    @Modifying
    @Query("DELETE FROM FatigueEvent e WHERE e.companyId = :companyId AND e.eventTimestamp < :cutoff")
    int deleteOlderThan(@Param("companyId") UUID companyId, @Param("cutoff") Instant cutoff);

    @Modifying
    @Query("DELETE FROM FatigueEvent e WHERE e.eventTimestamp < :cutoff")
    int deleteAllOlderThan(@Param("cutoff") Instant cutoff);
}
