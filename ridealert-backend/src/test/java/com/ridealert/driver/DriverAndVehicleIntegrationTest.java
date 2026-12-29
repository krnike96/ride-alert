package com.ridealert.driver;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.auth.api.AuthDtos;
import com.ridealert.driver.api.DriverDtos;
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

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    private String signupAdmin(String company, String username, String email) throws Exception {
        var req = new AuthDtos.AdminSignupRequest(company, username + "_" + UUID.randomUUID().toString().substring(0, 6),
                email, "StrongPass#2026", "Asia/Kolkata");
        String body = mockMvc.perform(post("/api/v1/auth/admin/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }
}
