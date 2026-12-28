package com.ridealert.common.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final Clock clock;

    public AuditService(AuditLogRepository auditLogRepository, Clock clock) {
        this.auditLogRepository = auditLogRepository;
        this.clock = clock;
    }

    @Transactional
    public void record(
            UUID companyId,
            AuditLog.ActorType actorType,
            UUID actorId,
            String action,
            String targetType,
            String targetId,
            Map<String, Object> metadata,
            String ipAddress
    ) {
        AuditLog entry = new AuditLog(
                UUID.randomUUID(),
                companyId,
                actorType,
                actorId,
                action,
                targetType,
                targetId,
                metadata,
                ipAddress,
                clock.instant()
        );
        auditLogRepository.save(entry);
    }
}
