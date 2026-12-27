package com.tomato.rider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.auth.repository.PasswordResetTokenRepository;
import com.tomato.auth.repository.RefreshTokenRepository;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.RateLimitService;
import com.tomato.rider.cache.NoOpRiderLocationCache;
import com.tomato.rider.domain.Rider;
import com.tomato.rider.domain.RiderAvailabilityStatus;
import com.tomato.rider.repository.RiderLocationHistoryRepository;
import com.tomato.rider.repository.RiderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RiderIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RiderRepository riderRepository;
    @Autowired private RiderLocationHistoryRepository historyRepository;
    @Autowired private NoOpRiderLocationCache locationCache;
    @Autowired private RateLimitService rateLimitService;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void resetDb() {
        rateLimitService.clearAll();
        locationCache.clearAll();
        historyRepository.deleteAll();
        riderRepository.deleteAll();
        passwordResetTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.findAll().stream()
                .filter(u -> !"admin@tomatolive.test".equalsIgnoreCase(u.getEmail()))
                .forEach(userRepository::delete);
    }

    @Test
    void fullRiderProfileAvailabilityLocationAndSecurityFlow() throws Exception {
        String riderA = registerRider("ra@example.com", "+919600000001");
        String riderB = registerRider("rb@example.com", "+919600000002");
        String customer = registerCustomer("rc@example.com", "+919600000003");
        String admin = loginAdmin();

        // Create profile
        MvcResult created = mockMvc.perform(post("/api/riders/me/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vehicleType", "MOTORCYCLE",
                                "vehicleRegistrationNumber", "TS09AB1234",
                                "maxOrderCapacity", 3
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.availabilityStatus").value("OFFLINE"))
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andReturn();
        String riderAId = readJson(created).path("data").path("id").asText();

        // Update profile
        mockMvc.perform(put("/api/riders/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vehicleType", "EV_BIKE",
                                "vehicleRegistrationNumber", "TS09EV9999",
                                "maxOrderCapacity", 2
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.vehicleType").value("EV_BIKE"));

        // Going AVAILABLE without location permission or GPS fix is rejected
        mockMvc.perform(patch("/api/riders/me/availability")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"availabilityStatus\":\"AVAILABLE\",\"hasLocationPermission\":false}"))
                .andExpect(status().isBadRequest());

        // Go AVAILABLE with initial GPS fix
        mockMvc.perform(patch("/api/riders/me/availability")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "availabilityStatus", "AVAILABLE",
                                "hasLocationPermission", true,
                                "latitude", 17.3850,
                                "longitude", 78.4867,
                                "accuracy", 12.5
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availabilityStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$.data.dispatchEligible").value(true));

        // Valid location update persists to DB, history, and cache
        Instant newerTs = Instant.now();
        mockMvc.perform(post("/api/riders/" + riderAId + "/location")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 17.3900,
                                "longitude", 78.4900,
                                "accuracy", 10.0,
                                "speed", 6.5,
                                "heading", 120.0,
                                "timestamp", newerTs.toString()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latitude").value(17.3900))
                .andExpect(jsonPath("$.data.locationFresh").value(true));

        // Out-of-order location update rejected
        mockMvc.perform(post("/api/riders/" + riderAId + "/location")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 17.3800,
                                "longitude", 78.4800,
                                "timestamp", newerTs.minusSeconds(10).toString()
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OUT_OF_ORDER_LOCATION"));

        // Excessively stale location update rejected
        mockMvc.perform(post("/api/riders/" + riderAId + "/location")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 17.3910,
                                "longitude", 78.4910,
                                "timestamp", Instant.now().minusSeconds(180).toString()
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("STALE_LOCATION_TIMESTAMP"));

        // Invalid latitude rejected
        mockMvc.perform(post("/api/riders/" + riderAId + "/location")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 120.0,
                                "longitude", 78.4910
                        ))))
                .andExpect(status().isBadRequest());

        // Rider B and Customer cannot update or view Rider A's precise location
        mockMvc.perform(post("/api/riders/" + riderAId + "/location")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 17.4000,
                                "longitude", 78.5000
                        ))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/riders/" + riderAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isForbidden());

        // Admin CAN inspect rider and verify/suspend
        mockMvc.perform(get("/api/riders/" + riderAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentLatitude").value(17.3900));

        // Simulate > 60s silence => effectiveAvailability becomes OFFLINE & dispatchEligible false
        Rider r = riderRepository.findById(UUID.fromString(riderAId)).orElseThrow();
        assertThat(r.hasFreshLocation(Instant.now().plusSeconds(61), 60)).isFalse();
        assertThat(r.effectiveAvailability(Instant.now().plusSeconds(61), 60))
                .isEqualTo(RiderAvailabilityStatus.OFFLINE);
        assertThat(historyRepository.findTop50ByRiderIdOrderByRecordedAtDesc(UUID.fromString(riderAId))).hasSize(2);

        // Admin suspends rider => rider cannot go online or push location
        mockMvc.perform(patch("/api/admin/riders/" + riderAId + "/suspension")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suspended\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availabilityStatus").value("SUSPENDED"));

        assertThat(locationCache.isInActiveGeo(UUID.fromString(riderAId))).isFalse();

        mockMvc.perform(patch("/api/riders/me/availability")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"availabilityStatus\":\"AVAILABLE\",\"hasLocationPermission\":true}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/riders/" + riderAId + "/location")
                        .header(HttpHeaders.AUTHORIZATION, bearer(riderA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 17.3950,
                                "longitude", 78.4950
                        ))))
                .andExpect(status().isForbidden());
    }

    private String registerRider(String email, String phone) throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/register/rider")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Rider",
                                "email", email,
                                "phoneNumber", phone,
                                "password", "StrongPass!1",
                                "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("accessToken").asText();
    }

    private String registerCustomer(String email, String phone) throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Customer",
                                "email", email,
                                "phoneNumber", phone,
                                "password", "StrongPass!1",
                                "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("accessToken").asText();
    }

    private String loginAdmin() throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@tomatolive.test",
                                "password", "AdminStrong!Password1"
                        ))))
                .andExpect(status().isOk()).andReturn()).path("data").path("accessToken").asText();
    }

    private JsonNode readJson(MvcResult r) throws Exception {
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
