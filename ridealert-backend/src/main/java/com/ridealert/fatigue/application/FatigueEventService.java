package com.ridealert.fatigue.application;

import com.ridealert.alert.domain.Alert;
import com.ridealert.alert.domain.AlertChangedEvent;
import com.ridealert.alert.domain.AlertRepository;
import com.ridealert.alert.domain.AlertSeverity;
import com.ridealert.common.error.DomainException;
import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.device.domain.DeviceRepository;
import com.ridealert.driver.domain.Driver;
import com.ridealert.driver.domain.DriverRepository;
import com.ridealert.fatigue.api.FatigueDtos;
import com.ridealert.fatigue.domain.FatigueEvent;
import com.ridealert.fatigue.domain.FatigueEventRecordedEvent;
import com.ridealert.fatigue.domain.FatigueEventRepository;
import com.ridealert.fatigue.domain.FatigueLevel;
import com.ridealert.fatigue.domain.LightCondition;
import com.ridealert.sync.domain.SyncLog;
import com.ridealert.sync.domain.SyncLogRepository;
import com.ridealert.sync.domain.SyncStatus;
import com.ridealert.trip.domain.Trip;
import com.ridealert.trip.domain.TripRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class FatigueEventService {

    private static final Duration MAX_FUTURE_SKEW = Duration.ofMinutes(5);

    private final TripRepository tripRepository;
    private final DriverRepository driverRepository;
    private final DeviceRepository deviceRepository;
    private final FatigueEventRepository eventRepository;
    private final AlertRepository alertRepository;
    private final SyncLogRepository syncLogRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public FatigueEventService(
            TripRepository tripRepository,
            DriverRepository driverRepository,
            DeviceRepository deviceRepository,
            FatigueEventRepository eventRepository,
            AlertRepository alertRepository,
            SyncLogRepository syncLogRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock
    ) {
        this.tripRepository = tripRepository;
        this.driverRepository = driverRepository;
        this.deviceRepository = deviceRepository;
        this.eventRepository = eventRepository;
        this.alertRepository = alertRepository;
        this.syncLogRepository = syncLogRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public IngestResult recordSingle(
            AuthenticatedPrincipal driverPrincipal,
            UUID tripId,
            FatigueDtos.FatigueEventRequest request
    ) {
        Trip trip = loadOwnedTrip(driverPrincipal, tripId);
        Driver driver = driverRepository.findById(trip.getDriverId())
                .orElseThrow(() -> DomainException.notFound("Driver not found."));
        return saveEventIdempotent(trip, driver, request, clock.instant());
    }

    @Transactional
    public FatigueDtos.BatchSyncResponse recordBatch(
            AuthenticatedPrincipal driverPrincipal,
            UUID tripId,
            FatigueDtos.BatchFatigueEventRequest request
    ) {
        Trip trip = loadOwnedTrip(driverPrincipal, tripId);
        Driver driver = driverRepository.findById(trip.getDriverId())
                .orElseThrow(() -> DomainException.notFound("Driver not found."));
        Instant now = clock.instant();

        int inserted = 0;
        int duplicates = 0;
        for (var eventReq : request.events()) {
            IngestResult result = saveEventIdempotent(trip, driver, eventReq, now);
            if (result.created()) {
                inserted++;
            } else {
                duplicates++;
            }
        }

        UUID deviceId = null;
        if (request.deviceIdentifier() != null && !request.deviceIdentifier().isBlank()) {
            deviceId = deviceRepository.findByCompanyIdAndDeviceIdentifier(
                            trip.getCompanyId(), request.deviceIdentifier().trim())
                    .map(d -> {
                        d.recordHeartbeat(driver.getId(), null, now);
                        return d.getId();
                    })
                    .orElse(null);
        }

        SyncLog syncLog = syncLogRepository.save(new SyncLog(
                UUID.randomUUID(),
                trip.getCompanyId(),
                deviceId,
                trip.getId(),
                request.events().size(),
                inserted,
                SyncStatus.SUCCESS,
                now
        ));

        return new FatigueDtos.BatchSyncResponse(
                syncLog.getId(),
                request.events().size(),
                inserted,
                duplicates,
                syncLog.getSyncStatus()
        );
    }

    private IngestResult saveEventIdempotent(
            Trip trip,
            Driver driver,
            FatigueDtos.FatigueEventRequest request,
            Instant now
    ) {
        if (request.eventTimestamp().isAfter(now.plus(MAX_FUTURE_SKEW))) {
            throw DomainException.badRequest("eventTimestamp cannot be more than 5 minutes in the future.");
        }

        Optional<FatigueEvent> existing = eventRepository.findByCompanyIdAndClientEventId(
                trip.getCompanyId(), request.clientEventId());
        if (existing.isPresent()) {
            FatigueEvent ev = existing.get();
            if (!ev.getTripId().equals(trip.getId())) {
                throw DomainException.conflict("clientEventId is already associated with another trip.");
            }
            UUID existingAlertId = alertRepository.findByFatigueEventId(ev.getId()).map(Alert::getId).orElse(null);
            return new IngestResult(toResponse(ev, existingAlertId), false);
        }

        LightCondition lightCondition = request.lightCondition() != null
                ? request.lightCondition()
                : LightCondition.NORMAL;

        FatigueEvent saved = eventRepository.save(new FatigueEvent(
                UUID.randomUUID(),
                trip.getCompanyId(),
                trip.getId(),
                request.clientEventId(),
                request.eventTimestamp(),
                request.fatigueLevel(),
                request.primarySignal(),
                request.eyeClosureScore(),
                request.driftScore(),
                lightCondition,
                request.latitude(),
                request.longitude(),
                now
        ));

        UUID alertId = null;
        if (saved.getFatigueLevel() == FatigueLevel.CRITICAL) {
            Alert alert = alertRepository.save(new Alert(
                    UUID.randomUUID(),
                    trip.getCompanyId(),
                    saved.getId(),
                    driver.getId(),
                    AlertSeverity.CRITICAL,
                    now
            ));
            alertId = alert.getId();
            eventPublisher.publishEvent(new AlertChangedEvent(
                    trip.getCompanyId(), alert.getId(), driver.getId(), driver.getName(),
                    alert.getSeverity(), false, null, null
            ));
        }

        eventPublisher.publishEvent(new FatigueEventRecordedEvent(
                trip.getCompanyId(), saved.getId(), trip.getId(), driver.getId(),
                driver.getName(), driver.getEmployeeCode(), saved.getFatigueLevel(),
                saved.getPrimarySignal(), saved.getLightCondition(),
                saved.getLatitude(), saved.getLongitude(), saved.getEventTimestamp()
        ));

        return new IngestResult(toResponse(saved, alertId), true);
    }

    private Trip loadOwnedTrip(AuthenticatedPrincipal driverPrincipal, UUID tripId) {
        Trip trip = tripRepository.findByCompanyIdAndId(driverPrincipal.companyId(), tripId)
                .orElseThrow(() -> DomainException.notFound("Trip not found."));
        if (!trip.getDriverId().equals(driverPrincipal.subjectId())) {
            throw DomainException.forbidden("You may only log events for your own trips.");
        }
        driverRepository.findByCompanyIdAndIdAndDeletedAtIsNull(
                        driverPrincipal.companyId(), driverPrincipal.subjectId())
                .filter(Driver::isLoginAllowed)
                .orElseThrow(() -> DomainException.forbidden("Driver account is not active."));
        return trip;
    }

    private static FatigueDtos.FatigueEventResponse toResponse(FatigueEvent e, UUID alertId) {
        return new FatigueDtos.FatigueEventResponse(
                e.getId(), e.getClientEventId(), e.getTripId(),
                e.getFatigueLevel(), alertId, e.getEventTimestamp()
        );
    }

    public record IngestResult(FatigueDtos.FatigueEventResponse response, boolean created) {
    }
}
