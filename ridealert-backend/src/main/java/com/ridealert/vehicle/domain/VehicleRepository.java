package com.ridealert.vehicle.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    Page<Vehicle> findAllByCompanyIdAndActiveTrue(UUID companyId, Pageable pageable);

    Optional<Vehicle> findByCompanyIdAndId(UUID companyId, UUID id);

    boolean existsByCompanyIdAndRegistrationNumberIgnoreCase(UUID companyId, String registrationNumber);
}
