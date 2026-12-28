package com.ridealert.fatigue.api;

import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.fatigue.application.FatigueEventService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/fatigue-events")
public class FatigueEventController {

    private final FatigueEventService fatigueEventService;

    public FatigueEventController(FatigueEventService fatigueEventService) {
        this.fatigueEventService = fatigueEventService;
    }

    @PostMapping
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<FatigueDtos.FatigueEventResponse> recordSingle(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID tripId,
            @Valid @RequestBody FatigueDtos.FatigueEventRequest request
    ) {
        var result = fatigueEventService.recordSingle(principal, tripId, request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.response());
    }

    @PostMapping("/batch")
    @PreAuthorize("hasRole('DRIVER')")
    public FatigueDtos.BatchSyncResponse recordBatch(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID tripId,
            @Valid @RequestBody FatigueDtos.BatchFatigueEventRequest request
    ) {
        return fatigueEventService.recordBatch(principal, tripId, request);
    }
}
