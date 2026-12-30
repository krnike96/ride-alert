package com.ridealert.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.auth.api.AuthDtos;
import com.ridealert.driver.domain.Driver;
import com.ridealert.driver.domain.DriverRepository;
import com.ridealert.tenant.domain.Company;
import com.ridealert.tenant.domain.CompanyRepository;
import com.ridealert.trip.api.TripDtos;
import com.ridealert.vehicle.domain.VehicleType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class DriverAndTokenAuthIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private DriverRepository driverRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void driverLoginRefreshRotationReuseRevocationAndLogout() throws Exception {
        Company company = companyRepository.save(new Company(UUID.randomUUID(), "Metro Rides", "Asia/Kolkata", Instant.now()));
        driverRepository.save(new Driver(
                UUID.randomUUID(), company.getId(), "DRV-500", passwordEncoder.encode("482910"),
                "Rohan Verma", null, null, null, true, VehicleType.TWO_WHEELER, Instant.now()
        ));

        // Wrong PIN rejected
        var wrongPin = new AuthDtos.DriverLoginRequest(company.getId(), "DRV-500", "000000", "dev-uuid-1", "2.0.0");
        mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPin)))
                .andExpect(status().isUnauthorized());

        // Valid login succeeds and returns tokens + driver info
        var login = new AuthDtos.DriverLoginRequest(company.getId(), "DRV-500", "482910", "dev-uuid-1", "2.0.0");
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.driver.employeeCode").value("DRV-500"))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String firstRefresh = loginJson.get("refreshToken").asText();

        // Refresh rotates token
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuthDtos.RefreshRequest(firstRefresh))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        String secondRefresh = objectMapper.readTree(refreshRes.getResponse().getContentAsString())
                .get("refreshToken").asText();
        assertThat(secondRefresh).isNotEqualTo(firstRefresh);

        // Reusing old refresh token triggers revocation of the new token too
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuthDtos.RefreshRequest(firstRefresh))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuthDtos.RefreshRequest(secondRefresh))))
                .andExpect(status().isUnauthorized());

        // Logout returns 204
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuthDtos.RefreshRequest(secondRefresh))))
                .andExpect(status().isNoContent());
    }

    @Test
    void enforcesSingleDeviceDriverSessionAllowsSameDeviceAndAdminRelease() throws Exception {
        var adminReq = new AuthDtos.AdminSignupRequest(
                "SingleDevice Co", "sd_adm_" + UUID.randomUUID().toString().substring(0, 6),
                "sd_" + UUID.randomUUID().toString().substring(0, 6) + "@fleet.example",
                "StrongPass#2026", "Asia/Kolkata"
        );
        String adminBody = mockMvc.perform(post("/api/v1/auth/admin/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode adminJson = objectMapper.readTree(adminBody);
        String adminToken = adminJson.get("accessToken").asText();
        UUID companyId = UUID.fromString(adminJson.get("user").get("companyId").asText());

        Driver driver = driverRepository.save(new Driver(
                UUID.randomUUID(), companyId, "DRV-SD1", passwordEncoder.encode("654321"),
                "Meera Nair", null, null, null, true, VehicleType.CAR, Instant.now()
        ));

        // Device 1 logs in
        var dev1Login = new AuthDtos.DriverLoginRequest(companyId, "DRV-SD1", "654321", "phone-1", "1.0");
        JsonNode dev1Json = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dev1Login)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String dev1Refresh = dev1Json.get("refreshToken").asText();

        // Device 2 rejected while idle (409 Conflict)
        var dev2Login = new AuthDtos.DriverLoginRequest(companyId, "DRV-SD1", "654321", "phone-2", "1.0");
        mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dev2Login)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("another device")));

        // Same device re-login succeeds and rotates out old token cleanly
        JsonNode dev1Relogin = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dev1Login)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String dev1NewAccess = dev1Relogin.get("accessToken").asText();
        String dev1NewRefresh = dev1Relogin.get("refreshToken").asText();
        assertThat(dev1NewRefresh).isNotEqualTo(dev1Refresh);

        // Device 1 starts an active trip -> Device 2 explicitly blocked with active-trip message
        mockMvc.perform(post("/api/v1/trips")
                        .header(AUTHORIZATION, "Bearer " + dev1NewAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TripDtos.StartTripRequest(UUID.randomUUID(), null, "phone-1", Instant.now()))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dev2Login)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("active trip")));

        // Admin releases session -> Device 1 access & refresh tokens are immediately rejected
        mockMvc.perform(post("/api/v1/drivers/" + driver.getId() + "/revoke-sessions")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/drivers/me")
                        .header(AUTHORIZATION, "Bearer " + dev1NewAccess))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuthDtos.RefreshRequest(dev1Refresh))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuthDtos.RefreshRequest(dev1NewRefresh))))
                .andExpect(status().isUnauthorized());

        // Device 2 logs in cleanly; Device 1's old access token STILL returns 401
        JsonNode dev2Json = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/driver/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dev2Login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString());
        String dev2Access = dev2Json.get("accessToken").asText();

        mockMvc.perform(get("/api/v1/drivers/me")
                        .header(AUTHORIZATION, "Bearer " + dev1NewAccess))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/drivers/me")
                        .header(AUTHORIZATION, "Bearer " + dev2Access))
                .andExpect(status().isOk());
    }
}
