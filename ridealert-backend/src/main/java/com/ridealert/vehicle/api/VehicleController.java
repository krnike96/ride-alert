package com.ridealert.vehicle.api;

import com.ridealert.common.error.DomainException;
import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.common.web.PageResponse;
import com.ridealert.vehicle.domain.Vehicle;
import com.ridealert.vehicle.domain.VehicleRepository;
import com.ridealert.vehicle.domain.VehicleType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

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
        return vehicleService.update(principal.companyId(), id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivate(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID id
    ) {
        vehicleService.deactivate(principal.companyId(), id);
        return ResponseEntity.noContent().build();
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

    public record VehicleResponse(UUID id, String registrationNumber, VehicleType vehicleType, boolean active) {
        static VehicleResponse from(Vehicle v) {
            return new VehicleResponse(v.getId(), v.getRegistrationNumber(), v.getVehicleType(), v.isActive());
        }
    }

    @Service
    public static class VehicleService {
        private final VehicleRepository vehicleRepository;
        private final Clock clock;

        public VehicleService(VehicleRepository vehicleRepository, Clock clock) {
            this.vehicleRepository = vehicleRepository;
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
            return VehicleResponse.from(saved);
        }

        @Transactional(readOnly = true)
        public PageResponse<VehicleResponse> list(UUID companyId, boolean includeInactive, Pageable pageable) {
            var page = includeInactive
                    ? vehicleRepository.findAllByCompanyId(companyId, pageable)
                    : vehicleRepository.findAllByCompanyIdAndActiveTrue(companyId, pageable);
            return PageResponse.from(page.map(VehicleResponse::from));
        }

        @Transactional
        public VehicleResponse update(UUID companyId, UUID vehicleId, UpdateVehicleRequest request) {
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
                    vehicle.deactivate(now);
                }
            }
            return VehicleResponse.from(vehicleRepository.save(vehicle));
        }

        @Transactional
        public void deactivate(UUID companyId, UUID vehicleId) {
            Vehicle vehicle = vehicleRepository.findByCompanyIdAndId(companyId, vehicleId)
                    .orElseThrow(() -> DomainException.notFound("Vehicle not found."));
            vehicle.deactivate(clock.instant());
            vehicleRepository.save(vehicle);
        }

        private static String normalizeRegistration(String raw) {
            return raw.trim().toUpperCase(Locale.ROOT);
        }
    }
}
