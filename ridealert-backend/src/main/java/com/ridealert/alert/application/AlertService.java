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
import com.ridealert.fatigue.domain.FatigueEvent;
import com.ridealert.fatigue.domain.FatigueEventRepository;
import com.ridealert.trip.domain.Trip;
import com.ridealert.trip.domain.TripRepository;
import com.ridealert.vehicle.domain.Vehicle;
import com.ridealert.vehicle.domain.VehicleRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AlertService {

    private final AlertRepository alertRepository;
    private final DriverRepository driverRepository;
    private final FatigueEventRepository fatigueEventRepository;
    private final TripRepository tripRepository;
    private final VehicleRepository vehicleRepository;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public AlertService(
            AlertRepository alertRepository,
            DriverRepository driverRepository,
            FatigueEventRepository fatigueEventRepository,
            TripRepository tripRepository,
            VehicleRepository vehicleRepository,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher,
            Clock clock
    ) {
        this.alertRepository = alertRepository;
        this.driverRepository = driverRepository;
        this.fatigueEventRepository = fatigueEventRepository;
        this.tripRepository = tripRepository;
        this.vehicleRepository = vehicleRepository;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<AlertView> list(UUID companyId, Boolean acknowledged, Pageable pageable) {
        Page<Alert> page = (acknowledged != null)
                ? alertRepository.findAllByCompanyIdAndAcknowledged(companyId, acknowledged, pageable)
                : alertRepository.findAllByCompanyId(companyId, pageable);

        Set<UUID> driverIds = page.getContent().stream().map(Alert::getDriverId).collect(Collectors.toSet());
        Map<UUID, Driver> driversById = driverIds.isEmpty()
                ? Map.of()
                : driverRepository.findAllById(driverIds).stream()
                        .filter(d -> d.getCompanyId().equals(companyId))
                        .collect(Collectors.toMap(Driver::getId, Function.identity()));

        Set<UUID> eventIds = page.getContent().stream().map(Alert::getFatigueEventId).collect(Collectors.toSet());
        Map<UUID, FatigueEvent> eventsById = eventIds.isEmpty()
                ? Map.of()
                : fatigueEventRepository.findAllById(eventIds).stream()
                        .filter(e -> e.getCompanyId().equals(companyId))
                        .collect(Collectors.toMap(FatigueEvent::getId, Function.identity()));
        Set<UUID> tripIds = eventsById.values().stream().map(FatigueEvent::getTripId).collect(Collectors.toSet());
        Map<UUID, Trip> tripsById = tripIds.isEmpty()
                ? Map.of()
                : tripRepository.findAllById(tripIds).stream()
                        .filter(t -> t.getCompanyId().equals(companyId))
                        .collect(Collectors.toMap(Trip::getId, Function.identity()));
        Set<UUID> vehicleIds = tripsById.values().stream()
                .map(Trip::getVehicleId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, Vehicle> vehiclesById = vehicleIds.isEmpty()
                ? Map.of()
                : vehicleRepository.findAllById(vehicleIds).stream()
                        .filter(v -> v.getCompanyId().equals(companyId))
                        .collect(Collectors.toMap(Vehicle::getId, Function.identity()));

        return PageResponse.from(page.map(alert -> {
            FatigueEvent ev = eventsById.get(alert.getFatigueEventId());
            Trip trip = ev != null ? tripsById.get(ev.getTripId()) : null;
            Vehicle vehicle = (trip != null && trip.getVehicleId() != null) ? vehiclesById.get(trip.getVehicleId()) : null;
            return toView(alert, driversById.get(alert.getDriverId()), vehicle);
        }));
    }

    @Transactional
    public AlertView acknowledge(AuthenticatedPrincipal actor, UUID alertId, String note, String ipAddress) {
        Alert alert = alertRepository.findByCompanyIdAndId(actor.companyId(), alertId)
                .orElseThrow(() -> DomainException.notFound("Alert not found."));

        Instant now = clock.instant();
        boolean updated = alert.acknowledge(actor.subjectId(), note, now);

        Driver driver = driverRepository.findByCompanyIdAndIdAndDeletedAtIsNull(actor.companyId(), alert.getDriverId())
                .orElseGet(() -> driverRepository.findById(alert.getDriverId())
                        .filter(d -> d.getCompanyId().equals(actor.companyId()))
                        .orElse(null));
        String driverName = driver != null ? driver.getName() : "Unknown";

        if (updated) {
            auditService.record(
                    actor.companyId(), AuditLog.ActorType.USER, actor.subjectId(),
                    "ALERT_ACKNOWLEDGED", "ALERT", alert.getId().toString(), Map.of(), ipAddress
            );
            eventPublisher.publishEvent(new AlertChangedEvent(
                    actor.companyId(), alert.getId(), alert.getDriverId(), driverName,
                    alert.getSeverity(), true, actor.usernameOrCode(), now
            ));
        }
        Vehicle vehicle = fatigueEventRepository.findById(alert.getFatigueEventId())
                .filter(e -> e.getCompanyId().equals(actor.companyId()))
                .flatMap(e -> tripRepository.findByCompanyIdAndId(actor.companyId(), e.getTripId()))
                .map(Trip::getVehicleId)
                .filter(Objects::nonNull)
                .flatMap(vid -> vehicleRepository.findByCompanyIdAndId(actor.companyId(), vid))
                .orElse(null);

        return toView(alert, driver, vehicle);
    }

    private static AlertView toView(Alert alert, Driver driver, Vehicle vehicle) {
        return new AlertView(
                alert.getId(),
                alert.getFatigueEventId(),
                alert.getDriverId(),
                driver != null ? driver.getName() : "Unknown",
                driver != null ? driver.getEmployeeCode() : null,
                vehicle != null ? vehicle.getId() : null,
                vehicle != null ? vehicle.getRegistrationNumber() : null,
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
            UUID vehicleId,
            String vehicleRegistrationNumber,
            AlertSeverity severity,
            boolean acknowledged,
            UUID acknowledgedBy,
            Instant acknowledgedAt,
            String note,
            Instant createdAt
    ) {
    }
}
