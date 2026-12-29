package com.ridealert.fleet.application;

import com.ridealert.alert.domain.AlertRepository;
import com.ridealert.common.error.DomainException;
import com.ridealert.common.web.PageResponse;
import com.ridealert.driver.api.DriverDtos;
import com.ridealert.driver.application.DriverService;
import com.ridealert.driver.domain.Driver;
import com.ridealert.driver.domain.DriverRepository;
import com.ridealert.fatigue.domain.FatigueEvent;
import com.ridealert.fatigue.domain.FatigueEventRepository;
import com.ridealert.fatigue.domain.FatigueLevel;
import com.ridealert.fatigue.domain.LightCondition;
import com.ridealert.fatigue.domain.PrimarySignal;
import com.ridealert.tenant.domain.Company;
import com.ridealert.tenant.domain.CompanyRepository;
import com.ridealert.trip.domain.Trip;
import com.ridealert.trip.domain.TripRepository;
import com.ridealert.vehicle.domain.Vehicle;
import com.ridealert.vehicle.domain.VehicleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class FleetAnalyticsService {

    private static final Duration ACTIVE_TRIP_LOOKBACK = Duration.ofHours(2);
    private static final long MAX_RANGE_DAYS = 90;
    private static final int MAX_DRIVER_EVENTS_PER_QUERY = 500;

    private final CompanyRepository companyRepository;
    private final DriverRepository driverRepository;
    private final TripRepository tripRepository;
    private final VehicleRepository vehicleRepository;
    private final FatigueEventRepository eventRepository;
    private final AlertRepository alertRepository;
    private final Clock clock;

    public FleetAnalyticsService(
            CompanyRepository companyRepository,
            DriverRepository driverRepository,
            TripRepository tripRepository,
            VehicleRepository vehicleRepository,
            FatigueEventRepository eventRepository,
            AlertRepository alertRepository,
            Clock clock
    ) {
        this.companyRepository = companyRepository;
        this.driverRepository = driverRepository;
        this.tripRepository = tripRepository;
        this.vehicleRepository = vehicleRepository;
        this.eventRepository = eventRepository;
        this.alertRepository = alertRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public FleetSummaryResponse getSummary(UUID companyId, LocalDate requestedDate, String requestedZone) {
        ZoneId zoneId = resolveZone(companyId, requestedZone);
        LocalDate date = requestedDate != null ? requestedDate : LocalDate.now(clock.withZone(zoneId));
        Instant from = date.atStartOfDay(zoneId).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(zoneId).toInstant();

        long activeDrivers = tripRepository.countActiveDriversSince(companyId, clock.instant().minus(ACTIVE_TRIP_LOOKBACK));
        long fatigueFlags = eventRepository.countByCompanyAndLevelsInRange(
                companyId, from, to, List.of(FatigueLevel.WARNING, FatigueLevel.CRITICAL));
        long criticalEvents = eventRepository.countByCompanyAndLevelsInRange(
                companyId, from, to, List.of(FatigueLevel.CRITICAL));
        long unacknowledgedAlerts = alertRepository.countByCompanyIdAndAcknowledgedFalse(companyId);

        return new FleetSummaryResponse(date, zoneId.getId(), activeDrivers, fatigueFlags, criticalEvents, unacknowledgedAlerts);
    }

    @Transactional(readOnly = true)
    public PageResponse<IncidentView> listIncidents(
            UUID companyId,
            Instant from,
            Instant to,
            FatigueLevel severity,
            Pageable pageable
    ) {
        Instant effectiveTo = to != null ? to.plusNanos(1000) : clock.instant().plusNanos(1000);
        Instant effectiveFrom = from != null ? from : effectiveTo.minus(Duration.ofDays(1));
        validateRange(effectiveFrom, effectiveTo);

        List<FatigueLevel> levels = (severity != null)
                ? List.of(severity)
                : List.of(FatigueLevel.WARNING, FatigueLevel.CRITICAL);

        Page<FatigueEvent> page = eventRepository.findIncidentsInRange(companyId, effectiveFrom, effectiveTo, levels, pageable);
        Map<UUID, Trip> trips = tripRepository.findAllById(
                        page.getContent().stream().map(FatigueEvent::getTripId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Trip::getId, Function.identity()));
        Map<UUID, Driver> drivers = driverRepository.findAllById(
                        trips.values().stream().map(Trip::getDriverId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Driver::getId, Function.identity()));
        Set<UUID> vehicleIds = trips.values().stream()
                .map(Trip::getVehicleId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, Vehicle> vehicles = vehicleIds.isEmpty()
                ? Map.of()
                : vehicleRepository.findAllById(vehicleIds).stream()
                        .filter(v -> v.getCompanyId().equals(companyId))
                        .collect(Collectors.toMap(Vehicle::getId, Function.identity()));

        return PageResponse.from(page.map(event -> {
            Trip trip = trips.get(event.getTripId());
            Driver driver = trip != null ? drivers.get(trip.getDriverId()) : null;
            Vehicle vehicle = (trip != null && trip.getVehicleId() != null) ? vehicles.get(trip.getVehicleId()) : null;
            return toIncidentView(event, driver, vehicle);
        }));
    }

    @Transactional(readOnly = true)
    public DriverOverviewResponse getDriverOverview(UUID companyId, UUID driverId, LocalDate requestedDate, String requestedZone) {
        Driver driver = driverRepository.findByCompanyIdAndIdAndDeletedAtIsNull(companyId, driverId)
                .orElseThrow(() -> DomainException.notFound("Driver not found."));
        ZoneId zoneId = resolveZone(companyId, requestedZone);
        LocalDate date = requestedDate != null ? requestedDate : LocalDate.now(clock.withZone(zoneId));
        Instant from = date.atStartOfDay(zoneId).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(zoneId).toInstant();

        List<FatigueEvent> events = eventRepository.findDriverEventsInRange(
                companyId, driverId, from, to, PageRequest.of(0, MAX_DRIVER_EVENTS_PER_QUERY));
        List<FatigueEvent> incidentEvents = events.stream()
                .filter(e -> e.getFatigueLevel() == FatigueLevel.WARNING || e.getFatigueLevel() == FatigueLevel.CRITICAL)
                .toList();
        Map<UUID, Trip> tripsById = incidentEvents.isEmpty()
                ? Map.of()
                : tripRepository.findAllById(incidentEvents.stream().map(FatigueEvent::getTripId).collect(Collectors.toSet()))
                        .stream().collect(Collectors.toMap(Trip::getId, Function.identity()));
        Set<UUID> vehicleIds = tripsById.values().stream()
                .map(Trip::getVehicleId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, Vehicle> vehiclesById = vehicleIds.isEmpty()
                ? Map.of()
                : vehicleRepository.findAllById(vehicleIds).stream()
                        .filter(v -> v.getCompanyId().equals(companyId))
                        .collect(Collectors.toMap(Vehicle::getId, Function.identity()));
        List<IncidentView> incidents = incidentEvents.stream()
                .map(e -> {
                    Trip trip = tripsById.get(e.getTripId());
                    Vehicle vehicle = (trip != null && trip.getVehicleId() != null)
                            ? vehiclesById.get(trip.getVehicleId())
                            : null;
                    return toIncidentView(e, driver, vehicle);
                })
                .toList();

        long criticalCount = incidents.stream().filter(i -> i.fatigueLevel() == FatigueLevel.CRITICAL).count();
        long tripCount = tripRepository.countDriverTripsInRange(companyId, driverId, from, to);
        boolean active = tripRepository.isDriverActiveSince(companyId, driverId, clock.instant().minus(ACTIVE_TRIP_LOOKBACK));

        Vehicle assignedVehicle = vehicleRepository
                .findByCompanyIdAndAssignedDriverIdAndActiveTrue(companyId, driverId)
                .orElse(null);

        return new DriverOverviewResponse(
                DriverService.toResponse(driver, assignedVehicle),
                date,
                zoneId.getId(),
                active ? "ACTIVE" : "INACTIVE",
                tripCount,
                incidents.size(),
                criticalCount,
                incidents
        );
    }

    @Transactional(readOnly = true)
    public List<TrendPoint> getDriverTrend(UUID companyId, UUID driverId, Instant from, Instant to) {
        driverRepository.findByCompanyIdAndIdAndDeletedAtIsNull(companyId, driverId)
                .orElseThrow(() -> DomainException.notFound("Driver not found."));
        Instant effectiveTo = to != null ? to.plusNanos(1000) : clock.instant().plusNanos(1000);
        Instant effectiveFrom = from != null ? from : effectiveTo.minus(Duration.ofDays(7));
        validateRange(effectiveFrom, effectiveTo);

        return eventRepository.findDriverEventsInRange(
                        companyId, driverId, effectiveFrom, effectiveTo, PageRequest.of(0, MAX_DRIVER_EVENTS_PER_QUERY)).stream()
                .map(e -> new TrendPoint(e.getEventTimestamp(), e.getFatigueLevel(), e.getPrimarySignal(), e.getLightCondition()))
                .toList();
    }

    private ZoneId resolveZone(UUID companyId, String requestedZone) {
        String zoneText = requestedZone;
        if (zoneText == null || zoneText.isBlank()) {
            zoneText = companyRepository.findById(companyId).map(Company::getTimezone).orElse("UTC");
        }
        try {
            return ZoneId.of(zoneText.trim());
        } catch (RuntimeException ex) {
            throw DomainException.badRequest("Invalid zoneId parameter.");
        }
    }

    private static void validateRange(Instant from, Instant to) {
        if (to.isBefore(from)) {
            throw DomainException.badRequest("'to' must not be before 'from'.");
        }
        if (Duration.between(from, to).compareTo(Duration.ofDays(MAX_RANGE_DAYS).plusMillis(1)) > 0) {
            throw DomainException.badRequest("Date range cannot exceed " + MAX_RANGE_DAYS + " days.");
        }
    }

    private static IncidentView toIncidentView(FatigueEvent e, Driver driver, Vehicle vehicle) {
        return new IncidentView(
                e.getId(),
                e.getTripId(),
                driver != null ? driver.getId() : null,
                driver != null ? driver.getName() : "Unknown",
                driver != null ? driver.getEmployeeCode() : null,
                vehicle != null ? vehicle.getId() : null,
                vehicle != null ? vehicle.getRegistrationNumber() : null,
                e.getEventTimestamp(),
                e.getFatigueLevel(),
                e.getPrimarySignal(),
                e.getLightCondition(),
                e.getLatitude(),
                e.getLongitude()
        );
    }

    public record FleetSummaryResponse(
            LocalDate date,
            String zoneId,
            long activeDrivers,
            long fatigueFlags,
            long criticalEvents,
            long unacknowledgedAlerts
    ) {
    }

    public record IncidentView(
            UUID id,
            UUID tripId,
            UUID driverId,
            String driverName,
            String employeeCode,
            UUID vehicleId,
            String vehicleRegistrationNumber,
            Instant eventTimestamp,
            FatigueLevel fatigueLevel,
            PrimarySignal primarySignal,
            LightCondition lightCondition,
            Double latitude,
            Double longitude
    ) {
    }

    public record TrendPoint(
            Instant eventTimestamp,
            FatigueLevel fatigueLevel,
            PrimarySignal primarySignal,
            LightCondition lightCondition
    ) {
    }

    public record DriverOverviewResponse(
            DriverDtos.DriverResponse driver,
            LocalDate date,
            String zoneId,
            String status,
            long totalTrips,
            long fatigueFlags,
            long criticalEvents,
            List<IncidentView> incidents
    ) {
    }
}
