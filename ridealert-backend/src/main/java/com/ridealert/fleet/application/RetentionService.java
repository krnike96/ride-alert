package com.ridealert.fleet.application;

import com.ridealert.auth.domain.RefreshTokenRepository;
import com.ridealert.common.audit.AuditLog;
import com.ridealert.common.audit.AuditService;
import com.ridealert.common.config.AppProperties;
import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.fatigue.domain.FatigueEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Service
public class RetentionService {

    private static final Logger log = LoggerFactory.getLogger(RetentionService.class);
    private static final Duration TOKEN_GRACE_PERIOD = Duration.ofDays(7);

    private final FatigueEventRepository fatigueEventRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditService auditService;
    private final AppProperties.RetentionProperties retentionProperties;
    private final Clock clock;

    public RetentionService(
            FatigueEventRepository fatigueEventRepository,
            RefreshTokenRepository refreshTokenRepository,
            AuditService auditService,
            AppProperties appProperties,
            Clock clock
    ) {
        this.fatigueEventRepository = fatigueEventRepository;
        this.refreshTokenRepository = refreshTokenRepository;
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

    @Scheduled(cron = "${app.retention.cleanup-cron:0 0 3 * * *}", zone = "UTC")
    @Transactional
    public ScheduledCleanupResult runScheduledCleanup() {
        Instant now = clock.instant();
        Instant eventCutoff = now.minus(Duration.ofDays(retentionProperties.eventRetentionDays()));
        Instant tokenCutoff = now.minus(TOKEN_GRACE_PERIOD);

        int deletedEvents = fatigueEventRepository.deleteAllOlderThan(eventCutoff);
        int deletedTokens = refreshTokenRepository.deleteExpiredOrRevokedBefore(tokenCutoff);
        log.info("Scheduled retention cleanup completed: deletedEvents={} deletedRefreshTokens={}",
                deletedEvents, deletedTokens);
        return new ScheduledCleanupResult(deletedEvents, deletedTokens);
    }

    public record RetentionResult(int retentionDays, Instant cutoff, int deletedEvents) {
    }

    public record ScheduledCleanupResult(int deletedEvents, int deletedRefreshTokens) {
    }
}
