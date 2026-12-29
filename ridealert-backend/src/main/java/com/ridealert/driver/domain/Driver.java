package com.ridealert.driver.domain;

import com.ridealert.vehicle.domain.VehicleType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "drivers")
public class Driver {

    @Id
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "employee_code", nullable = false, length = 64)
    private String employeeCode;

    @Column(name = "pin_hash", nullable = false, length = 255)
    private String pinHash;

    @Column(nullable = false, length = 255)
    private String name;

    @Column
    private String address;

    @Column(name = "personal_contact", length = 32)
    private String personalContact;

    @Column(name = "emergency_contact", length = 32)
    private String emergencyContact;

    @Column(name = "has_licence", nullable = false)
    private boolean hasLicence;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_vehicle_type", nullable = false, length = 20)
    private VehicleType defaultVehicleType;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Driver() {
    }

    public Driver(
            UUID id,
            UUID companyId,
            String employeeCode,
            String pinHash,
            String name,
            String address,
            String personalContact,
            String emergencyContact,
            boolean hasLicence,
            VehicleType defaultVehicleType,
            Instant now
    ) {
        this.id = id;
        this.companyId = companyId;
        this.employeeCode = employeeCode;
        this.pinHash = pinHash;
        this.name = name;
        this.address = address;
        this.personalContact = personalContact;
        this.emergencyContact = emergencyContact;
        this.hasLicence = hasLicence;
        this.defaultVehicleType = defaultVehicleType;
        this.active = true;
        this.failedLoginAttempts = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public boolean isLoginAllowed() {
        return active && deletedAt == null;
    }

    public void recordFailedLogin(Instant now, int maxAttempts, Duration lockDuration) {
        if (this.lockedUntil != null && !this.lockedUntil.isAfter(now)) {
            this.failedLoginAttempts = 0;
            this.lockedUntil = null;
        }
        this.failedLoginAttempts++;
        if (this.failedLoginAttempts >= maxAttempts) {
            this.lockedUntil = now.plus(lockDuration);
        }
        this.updatedAt = now;
    }

    public void recordSuccessfulLogin(Instant now) {
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.updatedAt = now;
    }

    public void resetPin(String newPinHash, Instant now) {
        this.pinHash = newPinHash;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.updatedAt = now;
    }

    public void softDelete(Instant now) {
        this.active = false;
        this.deletedAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public String getEmployeeCode() {
        return employeeCode;
    }

    public String getPinHash() {
        return pinHash;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public String getPersonalContact() {
        return personalContact;
    }

    public String getEmergencyContact() {
        return emergencyContact;
    }

    public boolean isHasLicence() {
        return hasLicence;
    }

    public VehicleType getDefaultVehicleType() {
        return defaultVehicleType;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
