package com.ridealert.fleet.application;

import com.ridealert.common.audit.AuditLog;
import com.ridealert.common.audit.AuditService;
import com.ridealert.common.config.AppProperties;
import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.fatigue.domain.FatigueEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Service
public class RetentionService {

    private final FatigueEventRepository fatigueEventRepository;
    private final AuditService auditService;
    private final AppProperties.RetentionProperties retentionProperties;
    private final Clock clock;

    public RetentionService(
            FatigueEventRepository fatigueEventRepository,
            AuditService auditService,
            AppProperties appProperties,
            Clock clock
    ) {
        this.fatigueEventRepository = fatigueEventRepository;
        this.auditService = auditService;
        this.retentionProperties = appProperties.retention();
        this.clock = clock;
    }

    @Transactional
    public RetentionResult runForCompany(AuthenticatedPrincipal actor, String ipAddress) {
        int days = retentionProperties.eventRetentionDays();
        Instant cutoff = clock.instant().minus(Duration.ofDays(days));
        int deletedEvents = fatigueEventRepository.deleteOlderThan(actor.companyId(), cutoff);

        auditService.record(
                actor.companyId(),
                AuditLog.ActorType.USER,
                actor.subjectId(),
                "RETENTION_RUN",
                "COMPANY",
                actor.companyId().toString(),
                Map.of("retentionDays", days, "deletedEvents", deletedEvents),
                ipAddress
        );
        return new RetentionResult(days, cutoff, deletedEvents);
    }

    public record RetentionResult(int retentionDays, Instant cutoff, int deletedEvents) {
    }
}
