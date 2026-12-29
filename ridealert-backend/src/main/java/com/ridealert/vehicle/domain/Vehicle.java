package com.ridealert.vehicle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "registration_number", nullable = false, length = 50)
    private String registrationNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 20)
    private VehicleType vehicleType;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "assigned_driver_id")
    private UUID assignedDriverId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Vehicle() {
    }

    public Vehicle(UUID id, UUID companyId, String registrationNumber, VehicleType vehicleType, Instant now) {
        this.id = id;
        this.companyId = companyId;
        this.registrationNumber = registrationNumber;
        this.vehicleType = vehicleType;
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String registrationNumber, VehicleType vehicleType, Instant now) {
        if (registrationNumber != null) {
            this.registrationNumber = registrationNumber;
        }
        if (vehicleType != null) {
            this.vehicleType = vehicleType;
        }
        this.updatedAt = now;
    }

    public void activate(Instant now) {
        this.active = true;
        this.updatedAt = now;
    }

    public void deactivate(Instant now) {
        this.active = false;
        this.assignedDriverId = null;
        this.updatedAt = now;
    }

    public void assignDriver(UUID driverId, Instant now) {
        this.assignedDriverId = driverId;
        this.updatedAt = now;
    }

    public void unassignDriver(Instant now) {
        this.assignedDriverId = null;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public VehicleType getVehicleType() {
        return vehicleType;
    }

    public boolean isActive() {
        return active;
    }

    public UUID getAssignedDriverId() {
        return assignedDriverId;
    }
}
