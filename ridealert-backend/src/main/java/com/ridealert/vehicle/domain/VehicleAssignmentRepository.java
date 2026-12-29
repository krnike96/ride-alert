package com.ridealert.vehicle.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VehicleAssignmentRepository extends JpaRepository<VehicleAssignment, UUID> {

    Optional<VehicleAssignment> findByCompanyIdAndVehicleIdAndUnassignedAtIsNull(UUID companyId, UUID vehicleId);

    Optional<VehicleAssignment> findByCompanyIdAndDriverIdAndUnassignedAtIsNull(UUID companyId, UUID driverId);

    Page<VehicleAssignment> findAllByCompanyIdAndVehicleIdOrderByAssignedAtDesc(
            UUID companyId, UUID vehicleId, Pageable pageable);
}
