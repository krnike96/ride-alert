package com.ridealert.trip.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "trips")
public class Trip {

    @Id
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "driver_id", nullable = false)
    private UUID driverId;

    @Column(name = "vehicle_id")
    private UUID vehicleId;

    @Column(name = "device_id")
    private UUID deviceId;

    @Column(name = "client_trip_id", nullable = false)
    private UUID clientTripId;

    @Column(name = "start_timestamp", nullable = false)
    private Instant startTimestamp;

    @Column(name = "end_timestamp")
    private Instant endTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TripStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Trip() {
    }

    public Trip(
            UUID id,
            UUID companyId,
            UUID driverId,
            UUID vehicleId,
            UUID deviceId,
            UUID clientTripId,
            Instant startTimestamp,
            Instant now
    ) {
        this.id = id;
        this.companyId = companyId;
        this.driverId = driverId;
        this.vehicleId = vehicleId;
        this.deviceId = deviceId;
        this.clientTripId = clientTripId;
        this.startTimestamp = startTimestamp;
        this.status = TripStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public boolean end(Instant requestedEnd, Instant now) {
        if (this.status == TripStatus.COMPLETED) {
            return false; // idempotent no-op
        }
        Instant effectiveEnd = requestedEnd.isBefore(this.startTimestamp) ? this.startTimestamp : requestedEnd;
        this.endTimestamp = effectiveEnd;
        this.status = TripStatus.COMPLETED;
        this.updatedAt = now;
        return true;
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

    public UUID getVehicleId() {
        return vehicleId;
    }

    public UUID getDeviceId() {
        return deviceId;
    }

    public UUID getClientTripId() {
        return clientTripId;
    }

    public Instant getStartTimestamp() {
        return startTimestamp;
    }

    public Instant getEndTimestamp() {
        return endTimestamp;
    }

    public TripStatus getStatus() {
        return status;
    }
}
