package com.ridealert.fatigue.domain;

import java.time.Instant;
import java.util.UUID;

public record FatigueEventRecordedEvent(
        UUID companyId,
        UUID eventId,
        UUID tripId,
        UUID driverId,
        String driverName,
        String employeeCode,
        FatigueLevel fatigueLevel,
        PrimarySignal primarySignal,
        LightCondition lightCondition,
        Double latitude,
        Double longitude,
        Instant eventTimestamp
) {
}
