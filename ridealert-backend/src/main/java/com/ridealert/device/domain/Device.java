package com.ridealert.device.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "devices")
public class Device {

    @Id
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "driver_id")
    private UUID driverId;

    @Column(name = "device_identifier", nullable = false, length = 255)
    private String deviceIdentifier;

    @Column(name = "app_version", length = 32)
    private String appVersion;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Device() {
    }

    public Device(UUID id, UUID companyId, UUID driverId, String deviceIdentifier, String appVersion, Instant now) {
        this.id = id;
        this.companyId = companyId;
        this.driverId = driverId;
        this.deviceIdentifier = deviceIdentifier;
        this.appVersion = appVersion;
        this.lastSeenAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void recordHeartbeat(UUID driverId, String appVersion, Instant now) {
        this.driverId = driverId;
        if (appVersion != null && !appVersion.isBlank()) {
            this.appVersion = appVersion.trim();
        }
        this.lastSeenAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public UUID getDriverId() {
        return driverId;
    }

    public String getDeviceIdentifier() {
        return deviceIdentifier;
    }

    public String getAppVersion() {
        return appVersion;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }
}
