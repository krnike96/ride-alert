package com.ridealert.fatigue.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "fatigue_events")
public class FatigueEvent {

    @Id
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "trip_id", nullable = false)
    private UUID tripId;

    @Column(name = "client_event_id", nullable = false)
    private UUID clientEventId;

    @Column(name = "event_timestamp", nullable = false)
    private Instant eventTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(name = "fatigue_level", nullable = false, length = 20)
    private FatigueLevel fatigueLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "primary_signal", nullable = false, length = 20)
    private PrimarySignal primarySignal;

    @Column(name = "eye_closure_score", precision = 4, scale = 3)
    private BigDecimal eyeClosureScore;

    @Column(name = "drift_score", precision = 4, scale = 3)
    private BigDecimal driftScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "light_condition", nullable = false, length = 20)
    private LightCondition lightCondition;

    @Column
    private Double latitude;

    @Column
    private Double longitude;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected FatigueEvent() {
    }

    public FatigueEvent(
            UUID id,
            UUID companyId,
            UUID tripId,
            UUID clientEventId,
            Instant eventTimestamp,
            FatigueLevel fatigueLevel,
            PrimarySignal primarySignal,
            BigDecimal eyeClosureScore,
            BigDecimal driftScore,
            LightCondition lightCondition,
            Double latitude,
            Double longitude,
            Instant createdAt
    ) {
        this.id = id;
        this.companyId = companyId;
        this.tripId = tripId;
        this.clientEventId = clientEventId;
        this.eventTimestamp = eventTimestamp;
        this.fatigueLevel = fatigueLevel;
        this.primarySignal = primarySignal;
        this.eyeClosureScore = eyeClosureScore;
        this.driftScore = driftScore;
        this.lightCondition = lightCondition;
        this.latitude = latitude;
        this.longitude = longitude;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public UUID getTripId() {
        return tripId;
    }

    public UUID getClientEventId() {
        return clientEventId;
    }

    public Instant getEventTimestamp() {
        return eventTimestamp;
    }

    public FatigueLevel getFatigueLevel() {
        return fatigueLevel;
    }

    public PrimarySignal getPrimarySignal() {
        return primarySignal;
    }

    public BigDecimal getEyeClosureScore() {
        return eyeClosureScore;
    }

    public BigDecimal getDriftScore() {
        return driftScore;
    }

    public LightCondition getLightCondition() {
        return lightCondition;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }
}
