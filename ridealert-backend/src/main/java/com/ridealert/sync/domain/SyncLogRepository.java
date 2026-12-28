package com.ridealert.sync.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SyncLogRepository extends JpaRepository<SyncLog, UUID> {
}
