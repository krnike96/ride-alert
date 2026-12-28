package com.ridealert.fleet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.auth.api.AuthDtos;
import com.ridealert.driver.api.DriverDtos;
import com.ridealert.fatigue.api.FatigueDtos;
import com.ridealert.fatigue.domain.FatigueLevel;
import com.ridealert.fatigue.domain.LightCondition;
import com.ridealert.fatigue.domain.PrimarySignal;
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
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class FleetAndAlertIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void summaryIncidentsDriverOverviewAndAlertAckWorkWithTenantIsolation() throws Exception {
        String adminA = signupAdmin("fleetA@co.example");
        String adminB = signupAdmin("fleetB@co.example");
        var driver = createDriver(adminA, "DRV-A1", "Aarav Patel", "123456");
        String driverToken = loginDriver("DRV-A1", "123456");

        Instant now = Instant.now();
        String tripBody = mockMvc.perform(post("/api/v1/trips")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TripDtos.StartTripRequest(UUID.randomUUID(), null, "dev-a1", now))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String tripId = objectMapper.readTree(tripBody).get("id").asText();

        String evBody = mockMvc.perform(post("/api/v1/trips/" + tripId + "/fatigue-events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FatigueDtos.FatigueEventRequest(
                                UUID.randomUUID(), now, FatigueLevel.CRITICAL, PrimarySignal.FACIAL,
                                LightCondition.NORMAL, new BigDecimal("0.950"), null, 19.0760, 72.8777))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String alertId = objectMapper.readTree(evBody).get("alertId").asText();

        // Admin A sees accurate KPIs & driverName in incidents
        mockMvc.perform(get("/api/v1/fleet/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDrivers").value(1))
                .andExpect(jsonPath("$.fatigueFlags").value(1))
                .andExpect(jsonPath("$.criticalEvents").value(1))
                .andExpect(jsonPath("$.unacknowledgedAlerts").value(1));

        mockMvc.perform(get("/api/v1/fleet/incidents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA)
                        .param("from", now.minusSeconds(3600).toString())
                        .param("to", now.plusSeconds(3600).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].driverName").value("Aarav Patel"))
                .andExpect(jsonPath("$.content[0].employeeCode").value("DRV-A1"));

        mockMvc.perform(get("/api/v1/fleet/drivers/" + driver.id() + "/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.criticalEvents").value(1));

        // Admin B sees zero data and cannot acknowledge Admin A's alert
        mockMvc.perform(get("/api/v1/fleet/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criticalEvents").value(0));

        mockMvc.perform(patch("/api/v1/alerts/" + alertId + "/acknowledge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminB))
                .andExpect(status().isNotFound());

        // Admin A acknowledges alert -> unacknowledgedAlerts drops to 0
        mockMvc.perform(patch("/api/v1/alerts/" + alertId + "/acknowledge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Driver instructed to rest.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acknowledged").value(true))
                .andExpect(jsonPath("$.note").value("Driver instructed to rest."));

        mockMvc.perform(get("/api/v1/fleet/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unacknowledgedAlerts").value(0));
    }

    private String signupAdmin(String email) throws Exception {
        var req = new AuthDtos.AdminSignupRequest("Fleet", "adm_" + UUID.randomUUID().toString().substring(0, 6),
                email, "StrongPass#2026", "Asia/Kolkata");
        String body = mockMvc.perform(post("/api/v1/auth/admin/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }

    private DriverDtos.DriverResponse createDriver(String adminToken, String code, String name, String pin) throws Exception {
        var req = new DriverDtos.CreateDriverRequest(code, pin, name, null, null, null, true, VehicleType.TRUCK);
        String body = mockMvc.perform(post("/api/v1/drivers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(body, DriverDtos.DriverResponse.class);
    }

    private String loginDriver(String code, String pin) throws Exception {
        var login = new AuthDtos.DriverLoginRequest(null, code, pin, "dev-" + code, "2.0.0");
        String body = mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }
}
