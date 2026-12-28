package com.ridealert.auth.api;

import com.ridealert.auth.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record AdminSignupRequest(
            @NotBlank @Size(min = 2, max = 120) String companyName,
            @NotBlank @Size(min = 3, max = 50)
            @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "username may only contain letters, numbers, '.', '_' or '-'")
            String username,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72, message = "password must be between 8 and 72 characters")
            String password,
            @Size(max = 64) String timezone
    ) {
    }

    public record AdminLoginRequest(
            @NotBlank @Size(max = 255) String identifier,
            @NotBlank @Size(max = 72) String password
    ) {
    }

    public record UserSummary(UUID id, UUID companyId, String username, String email, Role role) {
    }

    public record AdminAuthResponse(String accessToken, long expiresInSeconds, UserSummary user) {
    }

    public record DriverLoginRequest(
            UUID companyId,
            @NotBlank @Size(max = 64) String employeeCode,
            @NotBlank @Size(min = 4, max = 32) String pin,
            @Size(max = 255) String deviceIdentifier,
            @Size(max = 32) String appVersion
    ) {
    }

    public record DriverSummary(UUID id, UUID companyId, String employeeCode, String name) {
    }

    public record DriverAuthResponse(
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            DriverSummary driver
    ) {
    }

    public record RefreshRequest(String refreshToken) {
    }

    public record TokenRefreshResponse(
            String accessToken,
            String refreshToken,
            long expiresInSeconds
    ) {
    }
}
