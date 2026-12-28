package com.ridealert.device.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<Device, UUID> {

    Optional<Device> findByCompanyIdAndDeviceIdentifier(UUID companyId, String deviceIdentifier);
}
