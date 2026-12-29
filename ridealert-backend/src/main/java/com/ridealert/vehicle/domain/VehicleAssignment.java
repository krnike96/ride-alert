package com.ridealert.vehicle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vehicle_assignments")
public class VehicleAssignment {

    @Id
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "driver_id", nullable = false)
    private UUID driverId;

    @Column(name = "assigned_by")
    private UUID assignedBy;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    @Column(name = "unassigned_at")
    private Instant unassignedAt;

    @Column(name = "unassigned_by")
    private UUID unassignedBy;

    protected VehicleAssignment() {
    }

    public VehicleAssignment(
            UUID id,
            UUID companyId,
            UUID vehicleId,
            UUID driverId,
            UUID assignedBy,
            Instant assignedAt
    ) {
        this.id = id;
        this.companyId = companyId;
        this.vehicleId = vehicleId;
        this.driverId = driverId;
        this.assignedBy = assignedBy;
        this.assignedAt = assignedAt;
    }

    public void close(UUID unassignedBy, Instant now) {
        if (this.unassignedAt == null) {
            this.unassignedAt = now.isBefore(this.assignedAt) ? this.assignedAt : now;
            this.unassignedBy = unassignedBy;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public UUID getDriverId() {
        return driverId;
    }

    public UUID getAssignedBy() {
        return assignedBy;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Instant getUnassignedAt() {
        return unassignedAt;
    }

    public UUID getUnassignedBy() {
        return unassignedBy;
    }
}
