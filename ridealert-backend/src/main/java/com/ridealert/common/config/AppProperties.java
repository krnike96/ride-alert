package com.ridealert.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.Base64;
import java.util.List;

@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @Valid @NotNull JwtProperties jwt,
        @Valid @NotNull CorsProperties cors,
        @Valid @NotNull RetentionProperties retention,
        boolean openApiEnabled
) {
    public record JwtProperties(
            @NotBlank(message = "app.jwt.secret (JWT_SECRET) must be set")
            String secret,
            @NotBlank String issuer,
            @NotNull Duration webAccessTokenTtl,
            @NotNull Duration mobileAccessTokenTtl,
            @NotNull Duration webRefreshTokenTtl,
            @NotNull Duration mobileRefreshTokenTtl
    ) {
        private static final int MIN_SECRET_BYTES = 32;

        @AssertTrue(message = "app.jwt.secret must be valid Base64 decoding to at least 32 bytes (256 bits)")
        public boolean isSecretStrongEnough() {
            if (secret == null || secret.isBlank()) {
                return false;
            }
            try {
                byte[] decoded = Base64.getDecoder().decode(secret.trim());
                return decoded.length >= MIN_SECRET_BYTES;
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
    }

    public record CorsProperties(
            @NotEmpty(message = "app.cors.allowed-origins must contain at least one explicit origin")
            List<@NotBlank String> allowedOrigins
    ) {
        @AssertTrue(message = "app.cors.allowed-origins must not contain wildcard '*'")
        public boolean isNoWildcardOrigin() {
            return allowedOrigins != null && allowedOrigins.stream()
                    .noneMatch(origin -> origin != null && origin.trim().equals("*"));
        }
    }

    public record RetentionProperties(
            @Min(7) @Max(3650) int eventRetentionDays
    ) {
    }
}
