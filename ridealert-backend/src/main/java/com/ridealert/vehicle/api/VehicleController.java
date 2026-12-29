package com.ridealert.vehicle.api;

import com.ridealert.auth.domain.User;
import com.ridealert.auth.domain.UserRepository;
import com.ridealert.common.audit.AuditLog;
import com.ridealert.common.audit.AuditService;
import com.ridealert.common.error.DomainException;
import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.common.web.PageResponse;
import com.ridealert.driver.domain.Driver;
import com.ridealert.driver.domain.DriverRepository;
import com.ridealert.vehicle.domain.Vehicle;
import com.ridealert.vehicle.domain.VehicleAssignment;
import com.ridealert.vehicle.domain.VehicleAssignmentRepository;
import com.ridealert.vehicle.domain.VehicleRepository;
import com.ridealert.vehicle.domain.VehicleType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {

    private static final int MAX_PAGE = 10_000;

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<VehicleResponse> create(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody CreateVehicleRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(vehicleService.create(principal.companyId(), request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR', 'DRIVER')")
    public PageResponse<VehicleResponse> list(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestParam(defaultValue = "false") boolean includeInactive,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = Math.min(Math.max(page, 0), MAX_PAGE);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by("registrationNumber").ascending());
        return vehicleService.list(principal.companyId(), includeInactive, pageable);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public VehicleResponse update(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateVehicleRequest request
    ) {
        return vehicleService.update(principal, id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivate(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id
    ) {
        vehicleService.deactivate(principal, id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/assignment")
    @PreAuthorize("hasRole('ADMIN')")
    public VehicleResponse assign(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody AssignVehicleRequest request
    ) {
        return vehicleService.assign(principal, id, request.driverId());
    }

    @DeleteMapping("/{id}/assignment")
    @PreAuthorize("hasRole('ADMIN')")
    public VehicleResponse unassign(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id
    ) {
        return vehicleService.unassign(principal, id);
    }

    @GetMapping("/{id}/assignments")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public PageResponse<VehicleAssignmentResponse> history(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = Math.min(Math.max(page, 0), MAX_PAGE);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        return vehicleService.history(principal.companyId(), id, pageable);
    }

    public record CreateVehicleRequest(
            @NotBlank @Size(max = 50) String registrationNumber,
            @NotNull VehicleType vehicleType
    ) {
    }

    public record UpdateVehicleRequest(
            @Size(max = 50) String registrationNumber,
            VehicleType vehicleType,
            Boolean active
    ) {
    }

    public record AssignVehicleRequest(@NotNull UUID driverId) {
    }

    public record VehicleResponse(
            UUID id,
            String registrationNumber,
            VehicleType vehicleType,
            boolean active,
            UUID assignedDriverId,
            String assignedDriverName,
            String assignedDriverCode
    ) {
        static VehicleResponse from(Vehicle v, Driver driver) {
            return new VehicleResponse(
                    v.getId(),
                    v.getRegistrationNumber(),
                    v.getVehicleType(),
                    v.isActive(),
                    v.getAssignedDriverId(),
                    driver != null ? driver.getName() : null,
                    driver != null ? driver.getEmployeeCode() : null
            );
        }
    }

    public record VehicleAssignmentResponse(
            UUID id,
            UUID vehicleId,
            UUID driverId,
            String driverName,
            String driverEmployeeCode,
            UUID assignedBy,
            String assignedByUsername,
            Instant assignedAt,
            UUID unassignedBy,
            String unassignedByUsername,
            Instant unassignedAt
    ) {
    }

    @Service
    public static class VehicleService {
        private final VehicleRepository vehicleRepository;
        private final VehicleAssignmentRepository assignmentRepository;
        private final DriverRepository driverRepository;
        private final UserRepository userRepository;
        private final AuditService auditService;
        private final Clock clock;

        public VehicleService(
                VehicleRepository vehicleRepository,
                VehicleAssignmentRepository assignmentRepository,
                DriverRepository driverRepository,
                UserRepository userRepository,
                AuditService auditService,
                Clock clock
        ) {
            this.vehicleRepository = vehicleRepository;
            this.assignmentRepository = assignmentRepository;
            this.driverRepository = driverRepository;
            this.userRepository = userRepository;
            this.auditService = auditService;
            this.clock = clock;
        }

        @Transactional
        public VehicleResponse create(UUID companyId, CreateVehicleRequest request) {
            String reg = normalizeRegistration(request.registrationNumber());
            if (vehicleRepository.existsByCompanyIdAndRegistrationNumberIgnoreCase(companyId, reg)) {
                throw DomainException.conflict("Vehicle registration number already exists in this company.");
            }
            Vehicle saved = vehicleRepository.save(
                    new Vehicle(UUID.randomUUID(), companyId, reg, request.vehicleType(), clock.instant()));
            return VehicleResponse.from(saved, null);
        }

        @Transactional(readOnly = true)
        public PageResponse<VehicleResponse> list(UUID companyId, boolean includeInactive, Pageable pageable) {
            Page<Vehicle> page = includeInactive
                    ? vehicleRepository.findAllByCompanyId(companyId, pageable)
                    : vehicleRepository.findAllByCompanyIdAndActiveTrue(companyId, pageable);

            Set<UUID> driverIds = page.getContent().stream()
                    .map(Vehicle::getAssignedDriverId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            Map<UUID, Driver> driversById = driverIds.isEmpty()
                    ? Map.of()
                    : driverRepository.findAllById(driverIds).stream()
                            .filter(d -> d.getCompanyId().equals(companyId))
                            .collect(Collectors.toMap(Driver::getId, Function.identity()));

            return PageResponse.from(page.map(v -> VehicleResponse.from(
                    v,
                    v.getAssignedDriverId() != null ? driversById.get(v.getAssignedDriverId()) : null
            )));
        }

        @Transactional
        public VehicleResponse update(AuthenticatedPrincipal actor, UUID vehicleId, UpdateVehicleRequest request) {
            UUID companyId = actor.companyId();
            Vehicle vehicle = vehicleRepository.findByCompanyIdAndId(companyId, vehicleId)
                    .orElseThrow(() -> DomainException.notFound("Vehicle not found."));

            String normalizedReg = null;
            if (request.registrationNumber() != null) {
                normalizedReg = normalizeRegistration(request.registrationNumber());
                if (normalizedReg.isEmpty()) {
                    throw DomainException.badRequest("Registration number cannot be blank.");
                }
                if (vehicleRepository.existsByCompanyIdAndRegistrationNumberIgnoreCaseAndIdNot(
                        companyId, normalizedReg, vehicleId)) {
                    throw DomainException.conflict("Vehicle registration number already exists in this company.");
                }
            }

            Instant now = clock.instant();
            vehicle.update(normalizedReg, request.vehicleType(), now);
            if (request.active() != null) {
                if (request.active()) {
                    vehicle.activate(now);
                } else {
                    closeOpenAssignment(companyId, vehicle, actor.subjectId(), now);
                    vehicle.deactivate(now);
                }
            }

            Vehicle saved = vehicleRepository.save(vehicle);
            Driver assignedDriver = saved.getAssignedDriverId() != null
                    ? driverRepository.findById(saved.getAssignedDriverId())
                            .filter(d -> d.getCompanyId().equals(companyId))
                            .orElse(null)
                    : null;
            return VehicleResponse.from(saved, assignedDriver);
        }

        @Transactional
        public void deactivate(AuthenticatedPrincipal actor, UUID vehicleId) {
            UUID companyId = actor.companyId();
            Vehicle vehicle = vehicleRepository.findByCompanyIdAndId(companyId, vehicleId)
                    .orElseThrow(() -> DomainException.notFound("Vehicle not found."));
            Instant now = clock.instant();
            closeOpenAssignment(companyId, vehicle, actor.subjectId(), now);
            vehicle.deactivate(now);
            vehicleRepository.save(vehicle);
        }

        @Transactional
        public VehicleResponse assign(AuthenticatedPrincipal actor, UUID vehicleId, UUID driverId) {
            UUID companyId = actor.companyId();
            Vehicle vehicle = vehicleRepository.findByCompanyIdAndId(companyId, vehicleId)
                    .orElseThrow(() -> DomainException.notFound("Vehicle not found."));
            if (!vehicle.isActive()) {
                throw DomainException.badRequest("Cannot assign an inactive vehicle. Reactivate it first.");
            }

            Driver driver = driverRepository.findByCompanyIdAndIdAndDeletedAtIsNull(companyId, driverId)
                    .filter(Driver::isActive)
                    .orElseThrow(() -> DomainException.notFound("Active driver not found in this company."));

            if (driverId.equals(vehicle.getAssignedDriverId())) {
                return VehicleResponse.from(vehicle, driver);
            }

            Instant now = clock.instant();
            boolean flushed = false;
            UUID previousDriverId = vehicle.getAssignedDriverId();

            // Close current vehicle assignment if assigned to another driver.
            if (previousDriverId != null) {
                closeOpenAssignment(companyId, vehicle, actor.subjectId(), now);
                flushed = true;
            }

            // Enforce one active vehicle per driver: release any other vehicle held by this driver.
            var previousVehicleOpt = vehicleRepository.findByCompanyIdAndAssignedDriverId(companyId, driverId);
            UUID releasedVehicleId = null;
            if (previousVehicleOpt.isPresent() && !previousVehicleOpt.get().getId().equals(vehicleId)) {
                Vehicle previousVehicle = previousVehicleOpt.get();
                releasedVehicleId = previousVehicle.getId();
                closeOpenAssignment(companyId, previousVehicle, actor.subjectId(), now);
                flushed = true;
            }

            if (flushed) {
                assignmentRepository.flush();
                vehicleRepository.flush();
            }

            vehicle.assignDriver(driverId, now);
            Vehicle saved = vehicleRepository.saveAndFlush(vehicle);
            assignmentRepository.saveAndFlush(new VehicleAssignment(
                    UUID.randomUUID(), companyId, vehicleId, driverId, actor.subjectId(), now
            ));

            Map<String, Object> metadata = new HashMap<>();
            metadata.put("driverId", driverId.toString());
            metadata.put("employeeCode", driver.getEmployeeCode());
            if (previousDriverId != null) {
                metadata.put("previousDriverId", previousDriverId.toString());
            }
            if (releasedVehicleId != null) {
                metadata.put("releasedVehicleId", releasedVehicleId.toString());
            }
            auditService.record(
                    companyId, AuditLog.ActorType.USER, actor.subjectId(),
                    "VEHICLE_ASSIGNED", "VEHICLE", vehicleId.toString(),
                    metadata, null
            );

            return VehicleResponse.from(saved, driver);
        }

        @Transactional
        public VehicleResponse unassign(AuthenticatedPrincipal actor, UUID vehicleId) {
            UUID companyId = actor.companyId();
            Vehicle vehicle = vehicleRepository.findByCompanyIdAndId(companyId, vehicleId)
                    .orElseThrow(() -> DomainException.notFound("Vehicle not found."));

            UUID previousDriverId = vehicle.getAssignedDriverId();
            if (previousDriverId == null) {
                return VehicleResponse.from(vehicle, null);
            }

            Instant now = clock.instant();
            closeOpenAssignment(companyId, vehicle, actor.subjectId(), now);
            Vehicle saved = vehicleRepository.save(vehicle);

            auditService.record(
                    companyId, AuditLog.ActorType.USER, actor.subjectId(),
                    "VEHICLE_UNASSIGNED", "VEHICLE", vehicleId.toString(),
                    Map.of("previousDriverId", previousDriverId.toString()), null
            );

            return VehicleResponse.from(saved, null);
        }

        @Transactional(readOnly = true)
        public PageResponse<VehicleAssignmentResponse> history(UUID companyId, UUID vehicleId, Pageable pageable) {
            vehicleRepository.findByCompanyIdAndId(companyId, vehicleId)
                    .orElseThrow(() -> DomainException.notFound("Vehicle not found."));

            Page<VehicleAssignment> page = assignmentRepository
                    .findAllByCompanyIdAndVehicleIdOrderByAssignedAtDesc(companyId, vehicleId, pageable);

            Set<UUID> driverIds = new HashSet<>();
            Set<UUID> userIds = new HashSet<>();
            for (VehicleAssignment row : page.getContent()) {
                driverIds.add(row.getDriverId());
                if (row.getAssignedBy() != null) {
                    userIds.add(row.getAssignedBy());
                }
                if (row.getUnassignedBy() != null) {
                    userIds.add(row.getUnassignedBy());
                }
            }

            Map<UUID, Driver> driversById = driverIds.isEmpty()
                    ? Map.of()
                    : driverRepository.findAllById(driverIds).stream()
                            .filter(d -> d.getCompanyId().equals(companyId))
                            .collect(Collectors.toMap(Driver::getId, Function.identity()));

            Map<UUID, String> usernamesById = userIds.isEmpty()
                    ? Map.of()
                    : userRepository.findAllById(userIds).stream()
                            .filter(u -> u.getCompanyId().equals(companyId))
                            .collect(Collectors.toMap(User::getId, User::getUsername));

            return PageResponse.from(page.map(row -> {
                Driver d = driversById.get(row.getDriverId());
                return new VehicleAssignmentResponse(
                        row.getId(),
                        row.getVehicleId(),
                        row.getDriverId(),
                        d != null ? d.getName() : "Unknown",
                        d != null ? d.getEmployeeCode() : null,
                        row.getAssignedBy(),
                        row.getAssignedBy() != null ? usernamesById.get(row.getAssignedBy()) : null,
                        row.getAssignedAt(),
                        row.getUnassignedBy(),
                        row.getUnassignedBy() != null ? usernamesById.get(row.getUnassignedBy()) : null,
                        row.getUnassignedAt()
                );
            }));
        }

        private void closeOpenAssignment(UUID companyId, Vehicle vehicle, UUID actorId, Instant now) {
            assignmentRepository.findByCompanyIdAndVehicleIdAndUnassignedAtIsNull(companyId, vehicle.getId())
                    .ifPresent(open -> {
                        open.close(actorId, now);
                        assignmentRepository.save(open);
                    });
            vehicle.unassignDriver(now);
            vehicleRepository.save(vehicle);
        }

        private static String normalizeRegistration(String raw) {
            return raw.trim().toUpperCase(Locale.ROOT);
        }
    }
}
