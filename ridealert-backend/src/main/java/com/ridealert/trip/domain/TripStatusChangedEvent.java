package com.ridealert.trip.domain;

import java.time.Instant;
import java.util.UUID;

public record TripStatusChangedEvent(
        UUID companyId,
        UUID tripId,
        UUID driverId,
        String driverName,
        TripStatus status,
        Instant timestamp
) {
}
