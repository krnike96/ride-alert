package com.ridealert.common.security;

import com.ridealert.auth.domain.Role;
import com.ridealert.common.config.AppProperties;
import com.ridealert.common.error.DomainException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private final Instant fixedNow = Instant.parse("2026-12-28T09:00:00Z");
    private final AppProperties props = new AppProperties(
            new AppProperties.JwtProperties(
                    Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes()),
                    "ridealert-backend",
                    Duration.ofMinutes(15),
                    Duration.ofHours(1),
                    Duration.ofDays(7),
                    Duration.ofDays(30)
            ),
            new AppProperties.CorsProperties(List.of("http://localhost:5173")),
            new AppProperties.RetentionProperties(90),
            false
    );

    private JwtService serviceAt(Instant instant) {
        JwtCryptoConfig config = new JwtCryptoConfig();
        var key = config.jwtSecretKey(props);
        return new JwtService(
                config.jwtEncoder(key),
                config.jwtDecoder(key, props),
                props,
                Clock.fixed(instant, ZoneOffset.UTC)
        );
    }

    @Test
    void issuesAndParsesTenantScopedAccessToken() {
        JwtService jwtService = serviceAt(fixedNow);
        AuthenticatedPrincipal principal = new AuthenticatedPrincipal(
                UUID.randomUUID(), UUID.randomUUID(), Role.ADMIN, "admin@acme.com");

        var issued = jwtService.issueAccessToken(principal, Duration.ofMinutes(15));
        AuthenticatedPrincipal parsed = jwtService.parse(issued.value());

        assertThat(parsed).isEqualTo(principal);
        assertThat(issued.expiresInSeconds()).isEqualTo(900);
    }

    @Test
    void rejectsTamperedToken() {
        JwtService jwtService = serviceAt(fixedNow);
        AuthenticatedPrincipal principal = new AuthenticatedPrincipal(
                UUID.randomUUID(), UUID.randomUUID(), Role.DRIVER, "DRV-101");

        String token = jwtService.issueAccessToken(principal, Duration.ofMinutes(15)).value();
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> jwtService.parse(tampered))
                .isInstanceOf(DomainException.class);
    }
}
