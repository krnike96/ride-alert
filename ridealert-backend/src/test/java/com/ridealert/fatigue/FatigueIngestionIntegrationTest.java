package com.ridealert.fatigue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.auth.api.AuthDtos;
import com.ridealert.driver.api.DriverDtos;
import com.ridealert.fatigue.api.FatigueDtos;
import com.ridealert.fatigue.domain.FatigueLevel;
import com.ridealert.fatigue.domain.LightCondition;
import com.ridealert.fatigue.domain.PrimarySignal;
import com.ridealert.sync.domain.SyncLogRepository;
import com.ridealert.trip.api.TripDtos;
import com.ridealert.vehicle.domain.VehicleType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class FatigueIngestionIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SyncLogRepository syncLogRepository;

    @Test
    void recordsSingleAndBatchIdempotentlyCreatesCriticalAlertAndWritesSyncLog() throws Exception {
        String adminToken = signupAdmin("fatigue@co.example");
        String driver1Token = createAndLoginDriver(adminToken, "DRV-F1", "123456");
        String driver2Token = createAndLoginDriver(adminToken, "DRV-F2", "654321");

        String tripBody = mockMvc.perform(post("/api/v1/trips")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driver1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TripDtos.StartTripRequest(UUID.randomUUID(), null, "dev-f1", Instant.parse("2026-12-28T08:00:00Z")))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String tripId = objectMapper.readTree(tripBody).get("id").asText();

        UUID clientEventId1 = UUID.randomUUID();
        var criticalReq = new FatigueDtos.FatigueEventRequest(
                clientEventId1, Instant.parse("2026-12-28T08:15:00Z"), FatigueLevel.CRITICAL,
                PrimarySignal.FACIAL, LightCondition.NORMAL, new BigDecimal("0.920"), new BigDecimal("0.100"),
                18.5204, 73.8567
        );

        // Driver 2 cannot post to Driver 1's trip
        mockMvc.perform(post("/api/v1/trips/" + tripId + "/fatigue-events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driver2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(criticalReq)))
                .andExpect(status().isForbidden());

        // Single critical event creates an Alert
        String evBody = mockMvc.perform(post("/api/v1/trips/" + tripId + "/fatigue-events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driver1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(criticalReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.alertId").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String eventId = objectMapper.readTree(evBody).get("id").asText();

        // Retry same clientEventId -> 200 OK, no duplicate
        mockMvc.perform(post("/api/v1/trips/" + tripId + "/fatigue-events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driver1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(criticalReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(eventId));

        // Batch with 1 duplicate + 1 new WARNING event writes SyncLog
        var warningReq = new FatigueDtos.FatigueEventRequest(
                UUID.randomUUID(), Instant.parse("2026-12-28T08:20:00Z"), FatigueLevel.WARNING,
                PrimarySignal.MOTION, LightCondition.LOW, null, new BigDecimal("0.750"),
                18.5210, 73.8570
        );
        var batchReq = new FatigueDtos.BatchFatigueEventRequest("dev-f1", List.of(criticalReq, warningReq));

        mockMvc.perform(post("/api/v1/trips/" + tripId + "/fatigue-events/batch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driver1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batchReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(2))
                .andExpect(jsonPath("$.inserted").value(1))
                .andExpect(jsonPath("$.duplicatesSkipped").value(1))
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        assertThat(syncLogRepository.count()).isEqualTo(1);
    }

    private String signupAdmin(String email) throws Exception {
        var req = new AuthDtos.AdminSignupRequest("Fatigue Fleet", "admin_" + UUID.randomUUID().toString().substring(0, 6),
                email, "StrongPass#2026", "Asia/Kolkata");
        String body = mockMvc.perform(post("/api/v1/auth/admin/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }

    private String createAndLoginDriver(String adminToken, String code, String pin) throws Exception {
        var create = new DriverDtos.CreateDriverRequest(code, pin, "Driver " + code, null, null, null, true, VehicleType.TRUCK);
        mockMvc.perform(post("/api/v1/drivers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(create)))
                .andExpect(status().isCreated());

        var login = new AuthDtos.DriverLoginRequest(null, code, pin, "dev-" + code, "2.0.0");
        String body = mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }
}
