package com.ridealert.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.auth.api.AuthDtos;
import com.ridealert.driver.domain.Driver;
import com.ridealert.driver.domain.DriverRepository;
import com.ridealert.tenant.domain.Company;
import com.ridealert.tenant.domain.CompanyRepository;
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
}
