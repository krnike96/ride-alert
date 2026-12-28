package com.ridealert.alert.domain;

import java.time.Instant;
import java.util.UUID;

public record AlertChangedEvent(
        UUID companyId,
        UUID alertId,
        UUID driverId,
        String driverName,
        AlertSeverity severity,
        boolean acknowledged,
        String acknowledgedBy,
        Instant acknowledgedAt
) {
}
