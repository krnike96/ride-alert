package com.ridealert.sync.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sync_logs")
public class SyncLog {

    @Id
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "device_id")
    private UUID deviceId;

    @Column(name = "trip_id")
    private UUID tripId;

    @Column(name = "records_received", nullable = false)
    private int recordsReceived;

    @Column(name = "records_inserted", nullable = false)
    private int recordsInserted;

    @Enumerated(EnumType.STRING)
    @Column(name = "sync_status", nullable = false, length = 20)
    private SyncStatus syncStatus;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt;

    protected SyncLog() {
    }

    public SyncLog(
            UUID id,
            UUID companyId,
            UUID deviceId,
            UUID tripId,
            int recordsReceived,
            int recordsInserted,
            SyncStatus syncStatus,
            Instant syncedAt
    ) {
        this.id = id;
        this.companyId = companyId;
        this.deviceId = deviceId;
        this.tripId = tripId;
        this.recordsReceived = recordsReceived;
        this.recordsInserted = recordsInserted;
        this.syncStatus = syncStatus;
        this.syncedAt = syncedAt;
    }

    public UUID getId() {
        return id;
    }

    public SyncStatus getSyncStatus() {
        return syncStatus;
    }
}
