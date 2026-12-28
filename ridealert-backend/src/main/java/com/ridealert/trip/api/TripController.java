package com.ridealert.trip.api;

import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.common.web.PageResponse;
import com.ridealert.trip.application.TripService;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @PostMapping
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<TripDtos.TripResponse> startTrip(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody TripDtos.StartTripRequest request
    ) {
        var result = tripService.startTrip(principal, request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.response());
    }

    @PatchMapping("/{tripId}/end")
    @PreAuthorize("hasRole('DRIVER')")
    public TripDtos.TripResponse endTrip(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID tripId,
            @RequestBody(required = false) TripDtos.EndTripRequest request
    ) {
        return tripService.endTrip(principal, tripId, request);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR', 'DRIVER')")
    public PageResponse<TripDtos.TripResponse> listTrips(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestParam(required = false) UUID driverId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by("startTimestamp").descending());
        return tripService.listTrips(principal, driverId, pageable);
    }
}
