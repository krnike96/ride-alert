package com.ridealert.fleet.api;

import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.common.web.PageResponse;
import com.ridealert.fatigue.domain.FatigueLevel;
import com.ridealert.fleet.application.FleetAnalyticsService;
import com.ridealert.fleet.application.RetentionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/fleet")
@PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
public class FleetController {

    private final FleetAnalyticsService analyticsService;
    private final RetentionService retentionService;

    public FleetController(FleetAnalyticsService analyticsService, RetentionService retentionService) {
        this.analyticsService = analyticsService;
        this.retentionService = retentionService;
    }

    @GetMapping("/summary")
    public FleetAnalyticsService.FleetSummaryResponse summary(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String zoneId
    ) {
        return analyticsService.getSummary(principal.companyId(), date, zoneId);
    }

    @GetMapping("/incidents")
    public PageResponse<FleetAnalyticsService.IncidentView> incidents(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) FatigueLevel severity,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.min(Math.max(page, 0), 10_000);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        return analyticsService.listIncidents(principal.companyId(), from, to, severity, pageable);
    }

    @GetMapping("/drivers/{driverId}/overview")
    public FleetAnalyticsService.DriverOverviewResponse driverOverview(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID driverId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String zoneId
    ) {
        return analyticsService.getDriverOverview(principal.companyId(), driverId, date, zoneId);
    }

    @GetMapping("/drivers/{driverId}/fatigue-trend")
    public List<FleetAnalyticsService.TrendPoint> driverTrend(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID driverId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return analyticsService.getDriverTrend(principal.companyId(), driverId, from, to);
    }

    @PostMapping("/retention/run")
    @PreAuthorize("hasRole('ADMIN')")
    public RetentionService.RetentionResult runRetention(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest
    ) {
        return retentionService.runForCompany(principal, httpRequest.getRemoteAddr());
    }
}
