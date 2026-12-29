package com.ridealert.trip.application;

import com.ridealert.common.error.DomainException;
import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.common.web.PageResponse;
import com.ridealert.device.domain.Device;
import com.ridealert.device.domain.DeviceRepository;
import com.ridealert.driver.domain.Driver;
import com.ridealert.driver.domain.DriverRepository;
import com.ridealert.trip.api.TripDtos;
import com.ridealert.trip.domain.Trip;
import com.ridealert.trip.domain.TripRepository;
import com.ridealert.trip.domain.TripStatusChangedEvent;
import com.ridealert.vehicle.domain.VehicleRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class TripService {

    private static final Duration MAX_FUTURE_SKEW = Duration.ofMinutes(5);

    private final TripRepository tripRepository;
    private final DriverRepository driverRepository;
    private final VehicleRepository vehicleRepository;
    private final DeviceRepository deviceRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public TripService(
            TripRepository tripRepository,
            DriverRepository driverRepository,
            VehicleRepository vehicleRepository,
            DeviceRepository deviceRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock
    ) {
        this.tripRepository = tripRepository;
        this.driverRepository = driverRepository;
        this.vehicleRepository = vehicleRepository;
        this.deviceRepository = deviceRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public StartTripResult startTrip(AuthenticatedPrincipal driverPrincipal, TripDtos.StartTripRequest request) {
        UUID companyId = driverPrincipal.companyId();
        UUID driverId = driverPrincipal.subjectId();

        Optional<Trip> existing = tripRepository.findByCompanyIdAndClientTripId(companyId, request.clientTripId());
        if (existing.isPresent()) {
            Trip trip = existing.get();
            if (!trip.getDriverId().equals(driverId)) {
                throw DomainException.conflict("clientTripId is already assigned to another driver.");
            }
            return new StartTripResult(toResponse(trip), false);
        }

        Driver driver = driverRepository.findByCompanyIdAndIdAndDeletedAtIsNull(companyId, driverId)
                .filter(Driver::isLoginAllowed)
                .orElseThrow(() -> DomainException.forbidden("Driver account is not active."));

        UUID vehicleId = null;
        if (request.vehicleId() != null) {
            vehicleId = vehicleRepository.findByCompanyIdAndId(companyId, request.vehicleId())
                    .orElseThrow(() -> DomainException.notFound("Vehicle not found in this company."))
                    .getId();
        } else {
            vehicleId = vehicleRepository.findByCompanyIdAndAssignedDriverIdAndActiveTrue(companyId, driverId)
                    .map(vehicle -> vehicle.getId())
                    .orElse(null);
        }

        Instant now = clock.instant();
        UUID deviceId = upsertDevice(companyId, driverId, request.deviceIdentifier(), now);
        Instant startTime = request.startTimestamp() != null ? request.startTimestamp() : now;
        if (startTime.isAfter(now.plus(MAX_FUTURE_SKEW))) {
            throw DomainException.badRequest("startTimestamp cannot be more than 5 minutes in the future.");
        }

        Trip trip = tripRepository.save(new Trip(
                UUID.randomUUID(), companyId, driverId, vehicleId, deviceId,
                request.clientTripId(), startTime, now
        ));

        eventPublisher.publishEvent(new TripStatusChangedEvent(
                companyId, trip.getId(), driverId, driver.getName(), trip.getStatus(), startTime
        ));
        return new StartTripResult(toResponse(trip), true);
    }

    @Transactional
    public TripDtos.TripResponse endTrip(
            AuthenticatedPrincipal driverPrincipal,
            UUID tripId,
            TripDtos.EndTripRequest request
    ) {
        UUID companyId = driverPrincipal.companyId();
        UUID driverId = driverPrincipal.subjectId();

        Trip trip = tripRepository.findByCompanyIdAndId(companyId, tripId)
                .orElseThrow(() -> DomainException.notFound("Trip not found."));
        if (!trip.getDriverId().equals(driverId)) {
            throw DomainException.forbidden("You may only end your own trips.");
        }

        Instant now = clock.instant();
        Instant endTime = (request != null && request.endTimestamp() != null) ? request.endTimestamp() : now;
        if (endTime.isAfter(now.plus(MAX_FUTURE_SKEW))) {
            throw DomainException.badRequest("endTimestamp cannot be more than 5 minutes in the future.");
        }
        boolean transitioned = trip.end(endTime, now);

        if (transitioned) {
            String driverName = driverRepository.findById(driverId).map(Driver::getName).orElse("Unknown");
            eventPublisher.publishEvent(new TripStatusChangedEvent(
                    companyId, trip.getId(), driverId, driverName, trip.getStatus(), trip.getEndTimestamp()
            ));
        }
        return toResponse(trip);
    }

    @Transactional(readOnly = true)
    public PageResponse<TripDtos.TripResponse> listTrips(
            AuthenticatedPrincipal principal,
            UUID requestedDriverId,
            Pageable pageable
    ) {
        UUID effectiveDriverId = switch (principal.role()) {
            case DRIVER -> principal.subjectId();
            case ADMIN, OPERATOR -> requestedDriverId;
        };

        var page = (effectiveDriverId != null)
                ? tripRepository.findAllByCompanyIdAndDriverId(principal.companyId(), effectiveDriverId, pageable)
                : tripRepository.findAllByCompanyId(principal.companyId(), pageable);
        return PageResponse.from(page.map(TripService::toResponse));
    }

    private UUID upsertDevice(UUID companyId, UUID driverId, String rawIdentifier, Instant now) {
        if (rawIdentifier == null || rawIdentifier.isBlank()) {
            return null;
        }
        String identifier = rawIdentifier.trim();
        Device device = deviceRepository.findByCompanyIdAndDeviceIdentifier(companyId, identifier)
                .map(existing -> {
                    existing.recordHeartbeat(driverId, null, now);
                    return existing;
                })
                .orElseGet(() -> deviceRepository.save(new Device(
                        UUID.randomUUID(), companyId, driverId, identifier, null, now)));
        return device.getId();
    }

    private static TripDtos.TripResponse toResponse(Trip t) {
        return new TripDtos.TripResponse(
                t.getId(), t.getClientTripId(), t.getDriverId(), t.getVehicleId(),
                t.getDeviceId(), t.getStatus(), t.getStartTimestamp(), t.getEndTimestamp()
        );
    }

    public record StartTripResult(TripDtos.TripResponse response, boolean created) {
    }
}
