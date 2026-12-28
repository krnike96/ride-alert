package com.ridealert.trip.api;

import com.ridealert.trip.domain.TripStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class TripDtos {

    private TripDtos() {
    }

    public record StartTripRequest(
            @NotNull UUID clientTripId,
            UUID vehicleId,
            @Size(max = 255) String deviceIdentifier,
            Instant startTimestamp
    ) {
    }

    public record EndTripRequest(Instant endTimestamp) {
    }

    public record TripResponse(
            UUID id,
            UUID clientTripId,
            UUID driverId,
            UUID vehicleId,
            UUID deviceId,
            TripStatus status,
            Instant startTimestamp,
            Instant endTimestamp
    ) {
    }
}
