package com.ridealert.trip.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface TripRepository extends JpaRepository<Trip, UUID> {

    Optional<Trip> findByCompanyIdAndClientTripId(UUID companyId, UUID clientTripId);

    Optional<Trip> findByCompanyIdAndId(UUID companyId, UUID id);

    Page<Trip> findAllByCompanyId(UUID companyId, Pageable pageable);

    Page<Trip> findAllByCompanyIdAndDriverId(UUID companyId, UUID driverId, Pageable pageable);

    @Query("""
            SELECT COUNT(DISTINCT t.driverId)
              FROM Trip t
             WHERE t.companyId = :companyId
               AND t.status = 'ACTIVE'
               AND t.startTimestamp >= :since
            """)
    long countActiveDriversSince(@Param("companyId") UUID companyId, @Param("since") Instant since);

    @Query("""
            SELECT COUNT(t)
              FROM Trip t
             WHERE t.companyId = :companyId
               AND t.driverId = :driverId
               AND t.startTimestamp <= :to
               AND (t.endTimestamp IS NULL OR t.endTimestamp >= :from)
            """)
    long countDriverTripsInRange(
            @Param("companyId") UUID companyId,
            @Param("driverId") UUID driverId,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    @Query("""
            SELECT COUNT(t) > 0
              FROM Trip t
             WHERE t.companyId = :companyId
               AND t.driverId = :driverId
               AND t.status = 'ACTIVE'
               AND t.startTimestamp >= :since
            """)
    boolean isDriverActiveSince(
            @Param("companyId") UUID companyId,
            @Param("driverId") UUID driverId,
            @Param("since") Instant since
    );

    @Query("""
            SELECT COUNT(t) > 0
              FROM Trip t
             WHERE t.companyId = :companyId
               AND t.driverId = :driverId
               AND t.status = 'ACTIVE'
            """)
    boolean existsActiveTripForDriver(
            @Param("companyId") UUID companyId,
            @Param("driverId") UUID driverId
    );
}
