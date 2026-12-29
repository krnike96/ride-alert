package com.ridealert.common.error;

import com.ridealert.alert.domain.Alert;
import com.ridealert.alert.domain.AlertSeverity;
import com.ridealert.auth.domain.Role;
import com.ridealert.auth.domain.User;
import com.ridealert.driver.domain.Driver;
import com.ridealert.vehicle.domain.VehicleType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class BackendHardeningTest {

    @Test
    void userLockoutResetsAttemptsAfterExpiry() {
        Instant t0 = Instant.parse("2026-12-29T10:00:00Z");
        User user = new User(UUID.randomUUID(), UUID.randomUUID(), "ops", "ops@example.com", "hash", Role.ADMIN, t0);
        Duration lock = Duration.ofMinutes(15);

        for (int i = 0; i < 5; i++) {
            user.recordFailedLogin(t0, 5, lock);
        }
        assertThat(user.isLocked(t0.plusSeconds(60))).isTrue();

        Instant afterExpiry = t0.plus(lock).plusSeconds(1);
        user.recordFailedLogin(afterExpiry, 5, lock);
        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(user.isLocked(afterExpiry.plusSeconds(1))).isFalse();
    }

    @Test
    void driverLockoutResetsAttemptsAfterExpiry() {
        Instant t0 = Instant.parse("2026-12-29T10:00:00Z");
        Driver driver = new Driver(
                UUID.randomUUID(), UUID.randomUUID(), "DRV-1", "hash",
                "Test Driver", null, null, null, true, VehicleType.CAR, t0
        );
        Duration lock = Duration.ofMinutes(15);

        for (int i = 0; i < 5; i++) {
            driver.recordFailedLogin(t0, 5, lock);
        }
        assertThat(driver.isLocked(t0.plusSeconds(60))).isTrue();

        Instant afterExpiry = t0.plus(lock).plusSeconds(1);
        driver.recordFailedLogin(afterExpiry, 5, lock);
        assertThat(driver.isLocked(afterExpiry.plusSeconds(1))).isFalse();
    }

    @Test
    void alertAcknowledgeIsIdempotentAndPreservesFirstResponder() {
        Instant t0 = Instant.parse("2026-12-29T10:00:00Z");
        UUID firstUser = UUID.randomUUID();
        UUID secondUser = UUID.randomUUID();
        Alert alert = new Alert(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), AlertSeverity.CRITICAL, t0);

        assertThat(alert.acknowledge(firstUser, "Called driver", t0.plusSeconds(30))).isTrue();
        assertThat(alert.acknowledge(secondUser, "Duplicate ack", t0.plusSeconds(60))).isFalse();
        assertThat(alert.getAcknowledgedBy()).isEqualTo(firstUser);
        assertThat(alert.getNote()).isEqualTo("Called driver");
    }

    @Test
    void globalExceptionHandlerMaps404And405Safely() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/missing path");

        ProblemDetail notFound = handler.handleNotFound(new NoResourceFoundException(HttpMethod.GET, "/missing"), req);
        assertThat(notFound.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());

        ProblemDetail notAllowed = handler.handleMethodNotAllowed(new HttpRequestMethodNotSupportedException("DELETE"), req);
        assertThat(notAllowed.getStatus()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED.value());
    }
}
