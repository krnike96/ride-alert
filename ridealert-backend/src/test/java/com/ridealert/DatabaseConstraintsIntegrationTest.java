package com.ridealert;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class DatabaseConstraintsIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void sameVehicleRegistrationAllowedAcrossDifferentTenantsButBlockedWithinSameTenant() {
        UUID companyA = UUID.randomUUID();
        UUID companyB = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO companies (id, name) VALUES (?, ?)", companyA, "Alpha Fleet");
        jdbcTemplate.update("INSERT INTO companies (id, name) VALUES (?, ?)", companyB, "Beta Fleet");

        assertThatCode(() -> jdbcTemplate.update(
                "INSERT INTO vehicles (id, company_id, registration_number, vehicle_type) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), companyA, "MH12AB1234", "TWO_WHEELER"
        )).doesNotThrowAnyException();

        assertThatCode(() -> jdbcTemplate.update(
                "INSERT INTO vehicles (id, company_id, registration_number, vehicle_type) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), companyB, "MH12AB1234", "TWO_WHEELER"
        )).doesNotThrowAnyException();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO vehicles (id, company_id, registration_number, vehicle_type) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), companyA, "MH12AB1234", "TRUCK"
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void nullCompanyIdIsRejectedOnTenantOwnedTable() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO drivers (id, company_id, employee_code, pin_hash, name) VALUES (?, NULL, ?, ?, ?)",
                UUID.randomUUID(), "DRV-NULL", "hash", "Orphan Driver"
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void invalidLatitudeIsRejectedByCheckConstraint() {
        UUID companyId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO companies (id, name) VALUES (?, ?)", companyId, "Geo Fleet");
        jdbcTemplate.update(
                "INSERT INTO drivers (id, company_id, employee_code, pin_hash, name) VALUES (?, ?, ?, ?, ?)",
                driverId, companyId, "DRV-GEO", "hash", "Geo Driver");
        jdbcTemplate.update(
                "INSERT INTO trips (id, company_id, driver_id, client_trip_id, start_timestamp) VALUES (?, ?, ?, ?, now())",
                tripId, companyId, driverId, UUID.randomUUID());

        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO fatigue_events
                    (id, company_id, trip_id, client_event_id, event_timestamp, fatigue_level, primary_signal, latitude, longitude)
                VALUES (?, ?, ?, ?, now(), 'WARNING', 'FACIAL', 95.0, 73.8)
                """,
                UUID.randomUUID(), companyId, tripId, UUID.randomUUID()
        )).isInstanceOf(DataIntegrityViolationException.class);
    }
}
