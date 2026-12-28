package com.ridealert.fatigue.api;

import com.ridealert.fatigue.domain.FatigueLevel;
import com.ridealert.fatigue.domain.LightCondition;
import com.ridealert.fatigue.domain.PrimarySignal;
import com.ridealert.sync.domain.SyncStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class FatigueDtos {

    private FatigueDtos() {
    }

    public record FatigueEventRequest(
            @NotNull UUID clientEventId,
            @NotNull Instant eventTimestamp,
            @NotNull FatigueLevel fatigueLevel,
            @NotNull PrimarySignal primarySignal,
            LightCondition lightCondition,
            @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal eyeClosureScore,
            @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal driftScore,
            @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude
    ) {
    }

    public record FatigueEventResponse(
            UUID id,
            UUID clientEventId,
            UUID tripId,
            FatigueLevel fatigueLevel,
            UUID alertId,
            Instant eventTimestamp
    ) {
    }

    public record BatchFatigueEventRequest(
            @Size(max = 255) String deviceIdentifier,
            @NotEmpty @Size(max = 200) List<@Valid FatigueEventRequest> events
    ) {
    }

    public record BatchSyncResponse(
            UUID syncLogId,
            int received,
            int inserted,
            int duplicatesSkipped,
            SyncStatus status
    ) {
    }
}
