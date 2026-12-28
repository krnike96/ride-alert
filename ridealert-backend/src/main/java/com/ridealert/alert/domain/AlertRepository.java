package com.ridealert.alert.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AlertRepository extends JpaRepository<Alert, UUID> {

    Optional<Alert> findByCompanyIdAndId(UUID companyId, UUID id);

    Optional<Alert> findByFatigueEventId(UUID fatigueEventId);

    Page<Alert> findAllByCompanyIdAndAcknowledged(UUID companyId, boolean acknowledged, Pageable pageable);

    Page<Alert> findAllByCompanyId(UUID companyId, Pageable pageable);

    long countByCompanyIdAndAcknowledgedFalse(UUID companyId);
}
