package com.ridealert.vehicle.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    Page<Vehicle> findAllByCompanyId(UUID companyId, Pageable pageable);

    Page<Vehicle> findAllByCompanyIdAndActiveTrue(UUID companyId, Pageable pageable);

    Optional<Vehicle> findByCompanyIdAndId(UUID companyId, UUID id);

    Optional<Vehicle> findByCompanyIdAndAssignedDriverId(UUID companyId, UUID assignedDriverId);

    Optional<Vehicle> findByCompanyIdAndAssignedDriverIdAndActiveTrue(UUID companyId, UUID assignedDriverId);

    List<Vehicle> findAllByCompanyIdAndAssignedDriverIdInAndActiveTrue(UUID companyId, Collection<UUID> assignedDriverIds);

    boolean existsByCompanyIdAndRegistrationNumberIgnoreCase(UUID companyId, String registrationNumber);

    boolean existsByCompanyIdAndRegistrationNumberIgnoreCaseAndIdNot(UUID companyId, String registrationNumber, UUID id);
}
