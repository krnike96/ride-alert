package com.ridealert.alert.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "alerts")
public class Alert {

    @Id
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "fatigue_event_id", nullable = false, unique = true)
    private UUID fatigueEventId;

    @Column(name = "driver_id", nullable = false)
    private UUID driverId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlertSeverity severity;

    @Column(nullable = false)
    private boolean acknowledged;

    @Column(name = "acknowledged_by")
    private UUID acknowledgedBy;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Alert() {
    }

    public Alert(UUID id, UUID companyId, UUID fatigueEventId, UUID driverId, AlertSeverity severity, Instant createdAt) {
        this.id = id;
        this.companyId = companyId;
        this.fatigueEventId = fatigueEventId;
        this.driverId = driverId;
        this.severity = severity;
        this.acknowledged = false;
        this.createdAt = createdAt;
    }

    public boolean acknowledge(UUID userId, String note, Instant now) {
        if (this.acknowledged) {
            return false;
        }
        this.acknowledged = true;
        this.acknowledgedBy = userId;
        this.acknowledgedAt = now;
        this.note = (note == null || note.isBlank()) ? null : note.trim();
        return true;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public UUID getFatigueEventId() {
        return fatigueEventId;
    }

    public UUID getDriverId() {
        return driverId;
    }

    public AlertSeverity getSeverity() {
        return severity;
    }

    public boolean isAcknowledged() {
        return acknowledged;
    }

    public UUID getAcknowledgedBy() {
        return acknowledgedBy;
    }

    public Instant getAcknowledgedAt() {
        return acknowledgedAt;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
