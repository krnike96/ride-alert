package com.ridealert.trip;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.auth.api.AuthDtos;
import com.ridealert.driver.api.DriverDtos;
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
class TripIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void startTripIsIdempotentAndEndTripEnforcesOwnership() throws Exception {
        String adminToken = signupAdmin("trip@co.example");
        String driver1Token = createAndLoginDriver(adminToken, "DRV-1", "111111");
        String driver2Token = createAndLoginDriver(adminToken, "DRV-2", "222222");

        // Admin cannot start a trip (403)
        UUID clientTripId = UUID.randomUUID();
        var startReq = new TripDtos.StartTripRequest(clientTripId, null, "device-1", Instant.parse("2026-12-28T08:00:00Z"));
        mockMvc.perform(post("/api/v1/trips")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(startReq)))
                .andExpect(status().isForbidden());

        // Driver 1 starts trip -> 201
        String createdBody = mockMvc.perform(post("/api/v1/trips")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driver1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(startReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();
        String tripId = objectMapper.readTree(createdBody).get("id").asText();

        // Retry with same clientTripId -> 200 OK with same trip id
        mockMvc.perform(post("/api/v1/trips")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driver1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(startReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tripId));

        // Driver 2 CANNOT end Driver 1's trip -> 403
        mockMvc.perform(patch("/api/v1/trips/" + tripId + "/end")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driver2Token))
                .andExpect(status().isForbidden());

        // Driver 1 ends own trip -> COMPLETED
        mockMvc.perform(patch("/api/v1/trips/" + tripId + "/end")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driver1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endTimestamp\":\"2026-12-28T09:00:00Z\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Admin sees the trip in paginated history
        mockMvc.perform(get("/api/v1/trips")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    private String signupAdmin(String email) throws Exception {
        var req = new AuthDtos.AdminSignupRequest("Trip Fleet", "admin_" + UUID.randomUUID().toString().substring(0, 6),
                email, "StrongPass#2026", "Asia/Kolkata");
        String body = mockMvc.perform(post("/api/v1/auth/admin/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }

    private String createAndLoginDriver(String adminToken, String code, String pin) throws Exception {
        var create = new DriverDtos.CreateDriverRequest(code, pin, "Driver " + code, null, null, null, true, VehicleType.TWO_WHEELER);
        mockMvc.perform(post("/api/v1/drivers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(create)))
                .andExpect(status().isCreated());

        var login = new AuthDtos.DriverLoginRequest(null, code, pin, "device-" + code, "2.0.0");
        String body = mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }
}
