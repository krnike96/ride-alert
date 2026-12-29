package com.ridealert.driver.api;

import com.ridealert.vehicle.domain.VehicleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class DriverDtos {

    private DriverDtos() {
    }

    public record CreateDriverRequest(
            @NotBlank @Size(min = 2, max = 64)
            @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "employeeCode may only contain letters, numbers, '.', '_' or '-'")
            String employeeCode,
            @NotBlank @Size(min = 4, max = 32) String initialPin,
            @NotBlank @Size(max = 255) String name,
            @Size(max = 500) String address,
            @Size(max = 32) String personalContact,
            @Size(max = 32) String emergencyContact,
            boolean hasLicence,
            VehicleType defaultVehicleType
    ) {
    }

    public record ResetPinRequest(
            @NotBlank @Size(min = 4, max = 32) String newPin
    ) {
    }

    public record DriverResponse(
            UUID id,
            String employeeCode,
            String name,
            String address,
            String personalContact,
            String emergencyContact,
            boolean hasLicence,
            VehicleType defaultVehicleType,
            boolean active,
            UUID assignedVehicleId,
            String assignedVehicleRegistrationNumber,
            VehicleType assignedVehicleType
    ) {
    }
}
