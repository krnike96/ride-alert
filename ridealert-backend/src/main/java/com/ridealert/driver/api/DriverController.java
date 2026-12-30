package com.ridealert.driver.api;

import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.common.web.PageResponse;
import com.ridealert.driver.application.DriverService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/drivers")
public class DriverController {

    private final DriverService driverService;

    public DriverController(DriverService driverService) {
        this.driverService = driverService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DriverDtos.DriverResponse> create(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody DriverDtos.CreateDriverRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(driverService.create(principal, request, httpRequest.getRemoteAddr()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public PageResponse<DriverDtos.DriverResponse> list(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by("createdAt").descending());
        return driverService.list(principal.companyId(), pageable);
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('DRIVER')")
    public DriverDtos.DriverResponse me(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return driverService.getById(principal.companyId(), principal.subjectId());
    }

    @GetMapping("/{driverId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public DriverDtos.DriverResponse getById(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID driverId
    ) {
        return driverService.getById(principal.companyId(), driverId);
    }

    @PostMapping("/{driverId}/reset-pin")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> resetPin(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID driverId,
            @Valid @RequestBody DriverDtos.ResetPinRequest request,
            HttpServletRequest httpRequest
    ) {
        driverService.resetPin(principal, driverId, request.newPin(), httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{driverId}/revoke-sessions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> revokeSessions(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID driverId,
            HttpServletRequest httpRequest
    ) {
        driverService.revokeSessions(principal, driverId, httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{driverId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> archive(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID driverId,
            HttpServletRequest httpRequest
    ) {
        driverService.softDelete(principal, driverId, httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }
}
