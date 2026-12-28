package com.ridealert.alert.application;

import com.ridealert.alert.domain.Alert;
import com.ridealert.alert.domain.AlertChangedEvent;
import com.ridealert.alert.domain.AlertRepository;
import com.ridealert.alert.domain.AlertSeverity;
import com.ridealert.common.audit.AuditLog;
import com.ridealert.common.audit.AuditService;
import com.ridealert.common.error.DomainException;
import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.common.web.PageResponse;
import com.ridealert.driver.domain.Driver;
import com.ridealert.driver.domain.DriverRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class AlertService {

    private final AlertRepository alertRepository;
    private final DriverRepository driverRepository;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public AlertService(
            AlertRepository alertRepository,
            DriverRepository driverRepository,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher,
            Clock clock
    ) {
        this.alertRepository = alertRepository;
        this.driverRepository = driverRepository;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<AlertView> list(UUID companyId, Boolean acknowledged, Pageable pageable) {
        Page<Alert> page = (acknowledged != null)
                ? alertRepository.findAllByCompanyIdAndAcknowledged(companyId, acknowledged, pageable)
                : alertRepository.findAllByCompanyId(companyId, pageable);

        return PageResponse.from(page.map(alert -> {
            Driver driver = driverRepository.findById(alert.getDriverId()).orElse(null);
            return toView(alert, driver);
        }));
    }

    @Transactional
    public AlertView acknowledge(AuthenticatedPrincipal actor, UUID alertId, String note, String ipAddress) {
        Alert alert = alertRepository.findByCompanyIdAndId(actor.companyId(), alertId)
                .orElseThrow(() -> DomainException.notFound("Alert not found."));

        Instant now = clock.instant();
        alert.acknowledge(actor.subjectId(), note, now);

        Driver driver = driverRepository.findById(alert.getDriverId()).orElse(null);
        String driverName = driver != null ? driver.getName() : "Unknown";

        auditService.record(
                actor.companyId(), AuditLog.ActorType.USER, actor.subjectId(),
                "ALERT_ACKNOWLEDGED", "ALERT", alert.getId().toString(), Map.of(), ipAddress
        );
        eventPublisher.publishEvent(new AlertChangedEvent(
                actor.companyId(), alert.getId(), alert.getDriverId(), driverName,
                alert.getSeverity(), true, actor.usernameOrCode(), now
        ));
        return toView(alert, driver);
    }

    private static AlertView toView(Alert alert, Driver driver) {
        return new AlertView(
                alert.getId(),
                alert.getFatigueEventId(),
                alert.getDriverId(),
                driver != null ? driver.getName() : "Unknown",
                driver != null ? driver.getEmployeeCode() : null,
                alert.getSeverity(),
                alert.isAcknowledged(),
                alert.getAcknowledgedBy(),
                alert.getAcknowledgedAt(),
                alert.getNote(),
                alert.getCreatedAt()
        );
    }

    public record AlertView(
            UUID id,
            UUID fatigueEventId,
            UUID driverId,
            String driverName,
            String employeeCode,
            AlertSeverity severity,
            boolean acknowledged,
            UUID acknowledgedBy,
            Instant acknowledgedAt,
            String note,
            Instant createdAt
    ) {
    }
}
