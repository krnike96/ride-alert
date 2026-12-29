package com.ridealert.driver;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.auth.api.AuthDtos;
import com.ridealert.driver.api.DriverDtos;
import com.ridealert.fatigue.api.FatigueDtos;
import com.ridealert.fatigue.domain.FatigueLevel;
import com.ridealert.fatigue.domain.LightCondition;
import com.ridealert.fatigue.domain.PrimarySignal;
import com.ridealert.trip.api.TripDtos;
import com.ridealert.vehicle.api.VehicleController;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class DriverAndVehicleIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void enforcesStrictTenantIsolationForDriversAndVehicles() throws Exception {
        String tokenA = signupAdmin("Alpha Co", "admin_a", "a@alpha.example");
        String tokenB = signupAdmin("Beta Co", "admin_b", "b@beta.example");

        // Same vehicle registration allowed in different tenants
        var vehicleReq = new VehicleController.CreateVehicleRequest("MH14XY9999", VehicleType.TRUCK);
        String vehicleAJson = mockMvc.perform(post("/api/v1/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(vehicleReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String vehicleAId = objectMapper.readTree(vehicleAJson).get("id").asText();

        mockMvc.perform(post("/api/v1/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(vehicleReq)))
                .andExpect(status().isCreated());

        // Duplicate vehicle within same tenant rejected with 409
        mockMvc.perform(post("/api/v1/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(vehicleReq)))
                .andExpect(status().isConflict());

        // Admin A creates a second vehicle to verify duplicate conflict on rename
        var secondVehicleReq = new VehicleController.CreateVehicleRequest("KA01AB0002", VehicleType.CAR);
        String secondVehicleJson = mockMvc.perform(post("/api/v1/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(secondVehicleReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String secondVehicleId = objectMapper.readTree(secondVehicleJson).get("id").asText();

        // Admin B CANNOT update or deactivate Admin A's vehicle
        var updateVehicleReq = new VehicleController.UpdateVehicleRequest("MH14ZZ1111", VehicleType.TWO_WHEELER, null);
        mockMvc.perform(patch("/api/v1/vehicles/" + vehicleAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateVehicleReq)))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/vehicles/" + vehicleAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Admin A cannot rename second vehicle to collide with first
        var conflictingUpdate = new VehicleController.UpdateVehicleRequest("MH14XY9999", null, null);
        mockMvc.perform(patch("/api/v1/vehicles/" + secondVehicleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(conflictingUpdate)))
                .andExpect(status().isConflict());

        // Admin A updates vehicle A, rejects blank registration
        mockMvc.perform(patch("/api/v1/vehicles/" + vehicleAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new VehicleController.UpdateVehicleRequest("   ", null, null))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/v1/vehicles/" + vehicleAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateVehicleReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationNumber").value("MH14ZZ1111"))
                .andExpect(jsonPath("$.vehicleType").value("TWO_WHEELER"))
                .andExpect(jsonPath("$.active").value(true));

        // Admin A deactivates vehicle A (soft delete), hidden by default, visible with includeInactive=true
        mockMvc.perform(delete("/api/v1/vehicles/" + vehicleAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/v1/vehicles?includeInactive=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Admin A reactivates vehicle A via PATCH
        mockMvc.perform(patch("/api/v1/vehicles/" + vehicleAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new VehicleController.UpdateVehicleRequest(null, null, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/v1/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Admin A creates driver
        var driverReq = new DriverDtos.CreateDriverRequest(
                "DRV-10", "123456", "Vikram Singh", "Pune", "9999999999", "8888888888", true, VehicleType.TRUCK);
        String driverJson = mockMvc.perform(post("/api/v1/drivers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(driverReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeCode").value("DRV-10"))
                .andReturn().getResponse().getContentAsString();
        String driverId = objectMapper.readTree(driverJson).get("id").asText();

        // Admin B CANNOT read or delete Admin A's driver
        mockMvc.perform(get("/api/v1/drivers/" + driverId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/drivers/" + driverId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Admin A archives driver (soft delete), driver disappears from list
        mockMvc.perform(delete("/api/v1/drivers/" + driverId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/drivers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void enforcesOneDriverOneVehicleAssignmentAndStampsTripsAndIncidents() throws Exception {
        String companyName = "Fleet Trace Co " + UUID.randomUUID().toString().substring(0, 6);
        var adminAAuth = signupAdminAuth(companyName, "admin_trace", "trace_" + UUID.randomUUID().toString().substring(0, 6) + "@fleet.example");
        String adminA = adminAAuth.accessToken();
        UUID companyAId = adminAAuth.user().companyId();
        String adminB = signupAdmin("Other Co", "admin_other", "other_" + UUID.randomUUID().toString().substring(0, 6) + "@fleet.example");

        // Create two vehicles and two drivers in Tenant A
        String v1Id = createVehicle(adminA, "MH12TR0001", VehicleType.TRUCK);
        String v2Id = createVehicle(adminA, "MH12CR0002", VehicleType.CAR);
        String d1Id = createDriver(adminA, "DRV-101", "111111", "Asha Rao");
        String d2Id = createDriver(adminA, "DRV-102", "222222", "Rohan Das");

        // Cross-tenant assignment and history blocked with 404
        mockMvc.perform(put("/api/v1/vehicles/" + v1Id + "/assignment")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VehicleController.AssignVehicleRequest(UUID.fromString(d1Id)))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/vehicles/" + v1Id + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminB))
                .andExpect(status().isNotFound());

        // Assign V1 -> D1
        mockMvc.perform(put("/api/v1/vehicles/" + v1Id + "/assignment")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VehicleController.AssignVehicleRequest(UUID.fromString(d1Id)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedDriverId").value(d1Id))
                .andExpect(jsonPath("$.assignedDriverName").value("Asha Rao"));

        // Assign V2 -> D1 (one-driver-one-vehicle releases V1 automatically)
        mockMvc.perform(put("/api/v1/vehicles/" + v2Id + "/assignment")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VehicleController.AssignVehicleRequest(UUID.fromString(d1Id)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedDriverId").value(d1Id));

        mockMvc.perform(get("/api/v1/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + v1Id + "')].assignedDriverId").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue())))
                .andExpect(jsonPath("$.content[?(@.id=='" + v2Id + "')].assignedDriverId").value(org.hamcrest.Matchers.contains(d1Id)));

        // Reassign V2 -> D2
        mockMvc.perform(put("/api/v1/vehicles/" + v2Id + "/assignment")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VehicleController.AssignVehicleRequest(UUID.fromString(d2Id)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedDriverId").value(d2Id));

        // Driver D2 logs in, sees assigned vehicle on /drivers/me, and starts trip WITHOUT vehicleId -> backend stamps V2
        String driverToken = loginDriver(companyAId, "DRV-102", "222222");
        mockMvc.perform(get("/api/v1/drivers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedVehicleId").value(v2Id))
                .andExpect(jsonPath("$.assignedVehicleRegistrationNumber").value("MH12CR0002"))
                .andExpect(jsonPath("$.assignedVehicleType").value("CAR"));
        String tripJson = mockMvc.perform(post("/api/v1/trips")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TripDtos.StartTripRequest(UUID.randomUUID(), null, "phone-d2", Instant.now()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicleId").value(v2Id))
                .andReturn().getResponse().getContentAsString();
        String tripId = objectMapper.readTree(tripJson).get("id").asText();

        // Log critical fatigue event -> creates alert and incident linked to V2
        var eventReq = new FatigueDtos.FatigueEventRequest(
                UUID.randomUUID(),
                Instant.now(),
                FatigueLevel.CRITICAL,
                PrimarySignal.FACIAL,
                LightCondition.NORMAL,
                new BigDecimal("0.920"),
                new BigDecimal("0.100"),
                18.5204,
                73.8567
        );
        mockMvc.perform(post("/api/v1/trips/" + tripId + "/fatigue-events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(eventReq)))
                .andExpect(status().isCreated());

        // Unassign V2 -> active assignment cleared, but historical trip/incident/alert keep V2!
        mockMvc.perform(delete("/api/v1/vehicles/" + v2Id + "/assignment")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedDriverId").doesNotExist());

        mockMvc.perform(get("/api/v1/fleet/incidents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].vehicleId").value(v2Id))
                .andExpect(jsonPath("$.content[0].vehicleRegistrationNumber").value("MH12CR0002"));

        mockMvc.perform(get("/api/v1/alerts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].vehicleId").value(v2Id))
                .andExpect(jsonPath("$.content[0].vehicleRegistrationNumber").value("MH12CR0002"));

        // History for V2 shows both D2 (closed) and D1 (closed)
        mockMvc.perform(get("/api/v1/vehicles/" + v2Id + "/assignments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Reassign V1 -> D1, then archive D1 -> V1 automatically released
        mockMvc.perform(put("/api/v1/vehicles/" + v1Id + "/assignment")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VehicleController.AssignVehicleRequest(UUID.fromString(d1Id)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedDriverId").value(d1Id));

        mockMvc.perform(delete("/api/v1/drivers/" + d1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + v1Id + "')].assignedDriverId").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue())));
    }

    private String createVehicle(String token, String reg, VehicleType type) throws Exception {
        String body = mockMvc.perform(post("/api/v1/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VehicleController.CreateVehicleRequest(reg, type))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asText();
    }

    private String createDriver(String token, String code, String pin, String name) throws Exception {
        var req = new DriverDtos.CreateDriverRequest(code, pin, name, "Pune", "9999999999", "8888888888", true, VehicleType.CAR);
        String body = mockMvc.perform(post("/api/v1/drivers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asText();
    }

    private String loginDriver(UUID companyId, String code, String pin) throws Exception {
        var req = new AuthDtos.DriverLoginRequest(companyId, code, pin, "phone-d2", "1.0.0");
        String body = mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }

    private AuthDtos.AdminAuthResponse signupAdminAuth(String company, String username, String email) throws Exception {
        var req = new AuthDtos.AdminSignupRequest(company, username + "_" + UUID.randomUUID().toString().substring(0, 6),
                email, "StrongPass#2026", "Asia/Kolkata");
        String body = mockMvc.perform(post("/api/v1/auth/admin/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(body, AuthDtos.AdminAuthResponse.class);
    }

    private String signupAdmin(String company, String username, String email) throws Exception {
        return signupAdminAuth(company, username, email).accessToken();
    }
}
