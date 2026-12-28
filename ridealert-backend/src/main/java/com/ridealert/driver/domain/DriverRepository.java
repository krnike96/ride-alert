package com.ridealert.driver.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DriverRepository extends JpaRepository<Driver, UUID> {

    Optional<Driver> findByCompanyIdAndIdAndDeletedAtIsNull(UUID companyId, UUID id);

    Optional<Driver> findByCompanyIdAndEmployeeCodeIgnoreCaseAndDeletedAtIsNull(UUID companyId, String employeeCode);

    List<Driver> findAllByEmployeeCodeIgnoreCaseAndDeletedAtIsNull(String employeeCode);

    boolean existsByCompanyIdAndEmployeeCodeIgnoreCase(UUID companyId, String employeeCode);

    Page<Driver> findAllByCompanyIdAndDeletedAtIsNull(UUID companyId, Pageable pageable);
}
