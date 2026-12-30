package com.ridealert.driver.application;

import com.ridealert.auth.application.RefreshTokenService;
import com.ridealert.auth.domain.RefreshToken;
import com.ridealert.common.audit.AuditLog;
import com.ridealert.common.audit.AuditService;
import com.ridealert.common.error.DomainException;
import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.common.web.PageResponse;
import com.ridealert.driver.api.DriverDtos;
import com.ridealert.driver.domain.Driver;
import com.ridealert.driver.domain.DriverRepository;
import com.ridealert.vehicle.domain.Vehicle;
import com.ridealert.vehicle.domain.VehicleAssignmentRepository;
import com.ridealert.vehicle.domain.VehicleRepository;
import com.ridealert.vehicle.domain.VehicleType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DriverService {

    private final DriverRepository driverRepository;
    private final VehicleRepository vehicleRepository;
    private final VehicleAssignmentRepository vehicleAssignmentRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final Clock clock;

    public DriverService(
            DriverRepository driverRepository,
            VehicleRepository vehicleRepository,
            VehicleAssignmentRepository vehicleAssignmentRepository,
            PasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokenService,
            AuditService auditService,
            Clock clock
    ) {
        this.driverRepository = driverRepository;
        this.vehicleRepository = vehicleRepository;
        this.vehicleAssignmentRepository = vehicleAssignmentRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public DriverDtos.DriverResponse create(
            AuthenticatedPrincipal actor,
            DriverDtos.CreateDriverRequest request,
            String ipAddress
    ) {
        String code = request.employeeCode().trim();
        if (driverRepository.existsByCompanyIdAndEmployeeCodeIgnoreCase(actor.companyId(), code)) {
            throw DomainException.conflict("Driver employee code already exists in this company.");
        }

        VehicleType vehicleType = request.defaultVehicleType() != null
                ? request.defaultVehicleType()
                : VehicleType.TWO_WHEELER;

        Driver driver = driverRepository.save(new Driver(
                UUID.randomUUID(),
                actor.companyId(),
                code,
                passwordEncoder.encode(request.initialPin()),
                request.name().trim(),
                trimOrNull(request.address()),
                trimOrNull(request.personalContact()),
                trimOrNull(request.emergencyContact()),
                request.hasLicence(),
                vehicleType,
                clock.instant()
        ));

        auditService.record(
                actor.companyId(), AuditLog.ActorType.USER, actor.subjectId(),
                "DRIVER_CREATED", "DRIVER", driver.getId().toString(),
                Map.of("employeeCode", driver.getEmployeeCode()), ipAddress
        );
        return toResponse(driver);
    }

    @Transactional(readOnly = true)
    public PageResponse<DriverDtos.DriverResponse> list(UUID companyId, Pageable pageable) {
        Page<Driver> page = driverRepository.findAllByCompanyIdAndDeletedAtIsNull(companyId, pageable);
        Set<UUID> driverIds = page.getContent().stream().map(Driver::getId).collect(Collectors.toSet());
        Map<UUID, Vehicle> vehiclesByDriverId = driverIds.isEmpty()
                ? Map.of()
                : vehicleRepository.findAllByCompanyIdAndAssignedDriverIdInAndActiveTrue(companyId, driverIds)
                        .stream()
                        .collect(Collectors.toMap(Vehicle::getAssignedDriverId, Function.identity()));
        return PageResponse.from(page.map(d -> toResponse(d, vehiclesByDriverId.get(d.getId()))));
    }

    @Transactional(readOnly = true)
    public DriverDtos.DriverResponse getById(UUID companyId, UUID driverId) {
        Driver driver = findActiveOrThrow(companyId, driverId);
        Vehicle assigned = vehicleRepository.findByCompanyIdAndAssignedDriverIdAndActiveTrue(companyId, driverId)
                .orElse(null);
        return toResponse(driver, assigned);
    }

    @Transactional
    public void resetPin(AuthenticatedPrincipal actor, UUID driverId, String newPin, String ipAddress) {
        Driver driver = findActiveOrThrow(actor.companyId(), driverId);
        driver.resetPin(passwordEncoder.encode(newPin), clock.instant());
        refreshTokenService.revokeAll(RefreshToken.SubjectType.DRIVER, driver.getId());
        auditService.record(
                actor.companyId(), AuditLog.ActorType.USER, actor.subjectId(),
                "DRIVER_PIN_RESET", "DRIVER", driver.getId().toString(), Map.of(), ipAddress
        );
    }

    @Transactional
    public void revokeSessions(AuthenticatedPrincipal actor, UUID driverId, String ipAddress) {
        Driver driver = findActiveOrThrow(actor.companyId(), driverId);
        int revokedCount = refreshTokenService.revokeAll(RefreshToken.SubjectType.DRIVER, driver.getId());
        auditService.record(
                actor.companyId(), AuditLog.ActorType.USER, actor.subjectId(),
                "DRIVER_SESSIONS_REVOKED", "DRIVER", driver.getId().toString(),
                Map.of("revokedSessions", revokedCount), ipAddress
        );
    }

    @Transactional
    public void softDelete(AuthenticatedPrincipal actor, UUID driverId, String ipAddress) {
        Driver driver = findActiveOrThrow(actor.companyId(), driverId);
        var now = clock.instant();
        driver.softDelete(now);
        refreshTokenService.revokeAll(RefreshToken.SubjectType.DRIVER, driver.getId());

        vehicleAssignmentRepository.findByCompanyIdAndDriverIdAndUnassignedAtIsNull(actor.companyId(), driverId)
                .ifPresent(open -> {
                    open.close(actor.subjectId(), now);
                    vehicleAssignmentRepository.save(open);
                });
        vehicleRepository.findByCompanyIdAndAssignedDriverId(actor.companyId(), driverId)
                .ifPresent(vehicle -> {
                    vehicle.unassignDriver(now);
                    vehicleRepository.save(vehicle);
                });

        auditService.record(
                actor.companyId(), AuditLog.ActorType.USER, actor.subjectId(),
                "DRIVER_ARCHIVED", "DRIVER", driver.getId().toString(),
                Map.of("employeeCode", driver.getEmployeeCode()), ipAddress
        );
    }

    private Driver findActiveOrThrow(UUID companyId, UUID driverId) {
        return driverRepository.findByCompanyIdAndIdAndDeletedAtIsNull(companyId, driverId)
                .orElseThrow(() -> DomainException.notFound("Driver not found."));
    }

    private static String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    public static DriverDtos.DriverResponse toResponse(Driver d) {
        return toResponse(d, null);
    }

    public static DriverDtos.DriverResponse toResponse(Driver d, Vehicle assignedVehicle) {
        return new DriverDtos.DriverResponse(
                d.getId(), d.getEmployeeCode(), d.getName(), d.getAddress(),
                d.getPersonalContact(), d.getEmergencyContact(), d.isHasLicence(),
                d.getDefaultVehicleType(), d.isActive(),
                assignedVehicle != null ? assignedVehicle.getId() : null,
                assignedVehicle != null ? assignedVehicle.getRegistrationNumber() : null,
                assignedVehicle != null ? assignedVehicle.getVehicleType() : null
        );
    }
}
