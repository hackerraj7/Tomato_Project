package com.tomato.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.auth.domain.AccountStatus;
import com.tomato.auth.domain.PasswordResetToken;
import com.tomato.auth.domain.User;
import com.tomato.auth.repository.PasswordResetTokenRepository;
import com.tomato.auth.repository.RefreshTokenRepository;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.RateLimitService;
import com.tomato.auth.security.TokenHashService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenHashService tokenHashService;

    @Autowired
    private RateLimitService rateLimitService;

    @BeforeEach
    void setUp() {
        rateLimitService.clearAll();
        passwordResetTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        // Preserve bootstrapped admin account across tests
        userRepository.findAll().stream()
                .filter(u -> !"admin@tomatolive.test".equalsIgnoreCase(u.getEmail()))
                .forEach(userRepository::delete);
    }

    @Test
    void customerRegistrationHashesPasswordAndIgnoresInjectedAdminRole() throws Exception {
        String payload = objectMapper.writeValueAsString(Map.of(
                "fullName", "Aarav Mehta",
                "email", "aarav@example.com",
                "phoneNumber", "+919876543210",
                "password", "StrongPass!1",
                "confirmPassword", "StrongPass!1",
                "role", "ADMIN"
        ));

        MvcResult result = mockMvc.perform(post("/api/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").value(900))
                .andExpect(jsonPath("$.data.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.user.passwordHash").doesNotExist())
                .andExpect(cookie().exists("tomato_refresh_token"))
                .andExpect(cookie().httpOnly("tomato_refresh_token", true))
                .andReturn();

        User saved = userRepository.findByEmailIgnoreCase("aarav@example.com").orElseThrow();
        assertThat(saved.getPasswordHash()).isNotEqualTo("StrongPass!1");
        assertThat(passwordEncoder.matches("StrongPass!1", saved.getPasswordHash())).isTrue();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("StrongPass!1");
    }

    @Test
    void restaurantAndRiderRegistrationAssignExpectedRoles() throws Exception {
        String restaurantPayload = objectMapper.writeValueAsString(Map.of(
                "fullName", "Meera Nair",
                "restaurantName", "Spice Courtyard",
                "email", "meera@spice.com",
                "phoneNumber", "+919876543211",
                "password", "StrongPass!1",
                "confirmPassword", "StrongPass!1"
        ));

        mockMvc.perform(post("/api/auth/register/restaurant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.role").value("RESTAURANT"))
                .andExpect(jsonPath("$.data.user.restaurantName").value("Spice Courtyard"));

        String riderPayload = objectMapper.writeValueAsString(Map.of(
                "fullName", "Rohan Verma",
                "email", "rohan@fleet.com",
                "phoneNumber", "+919876543212",
                "password", "StrongPass!1",
                "confirmPassword", "StrongPass!1"
        ));

        mockMvc.perform(post("/api/auth/register/rider")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(riderPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.role").value("RIDER"));
    }

    @Test
    void duplicateEmailInvalidEmailAndWeakPasswordAreRejected() throws Exception {
        registerCustomer("dup@example.com", "+919800000001");

        // Duplicate email
        String duplicate = objectMapper.writeValueAsString(Map.of(
                "fullName", "Duplicate User",
                "email", "dup@example.com",
                "phoneNumber", "+919800000002",
                "password", "StrongPass!1",
                "confirmPassword", "StrongPass!1"
        ));
        mockMvc.perform(post("/api/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicate))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));

        // Invalid email
        String invalidEmail = objectMapper.writeValueAsString(Map.of(
                "fullName", "Bad Email",
                "email", "not-an-email",
                "phoneNumber", "+919800000003",
                "password", "StrongPass!1",
                "confirmPassword", "StrongPass!1"
        ));
        mockMvc.perform(post("/api/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidEmail))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // Weak password
        String weakPassword = objectMapper.writeValueAsString(Map.of(
                "fullName", "Weak Pass",
                "email", "weak@example.com",
                "phoneNumber", "+919800000004",
                "password", "simple",
                "confirmPassword", "simple"
        ));
        mockMvc.perform(post("/api/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(weakPassword))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void loginSuccessWrongPasswordAndSuspendedAccountRejection() throws Exception {
        registerCustomer("login@example.com", "+919800000010");

        // Wrong password
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "login@example.com",
                                "password", "WrongPass!9"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password."));

        // Valid login
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "login@example.com",
                                "password", "StrongPass!1"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();

        String accessToken = extractAccessToken(loginResult);

        // /api/auth/me works
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("login@example.com"));

        // Suspend account -> existing token rejected AND login rejected
        User user = userRepository.findByEmailIgnoreCase("login@example.com").orElseThrow();
        user.setAccountStatus(AccountStatus.SUSPENDED);
        userRepository.save(user);

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "login@example.com",
                                "password", "StrongPass!1"
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
    }

    @Test
    void refreshTokenRotatesAndRejectsReuseAndLogoutRevokes() throws Exception {
        MvcResult reg = registerCustomer("rotate@example.com", "+919800000020");
        Cookie initialCookie = reg.getResponse().getCookie("tomato_refresh_token");
        assertThat(initialCookie).isNotNull();

        // Cross-origin CSRF rejection check (blocked with 403 by CORS/CSRF origin defense)
        mockMvc.perform(post("/api/auth/refresh")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .cookie(initialCookie))
                .andExpect(status().isForbidden());

        // Legitimate refresh rotates token
        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .cookie(initialCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();

        Cookie rotatedCookie = refreshed.getResponse().getCookie("tomato_refresh_token");
        assertThat(rotatedCookie).isNotNull();
        assertThat(rotatedCookie.getValue()).isNotEqualTo(initialCookie.getValue());

        // Reusing old token triggers family revocation
        mockMvc.perform(post("/api/auth/refresh").cookie(initialCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSED"));

        // Rotated token from compromised family is now also revoked
        mockMvc.perform(post("/api/auth/refresh").cookie(rotatedCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSED"));

        // Fresh login -> logout -> refresh fails
        MvcResult freshLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "rotate@example.com",
                                "password", "StrongPass!1"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie freshCookie = freshLogin.getResponse().getCookie("tomato_refresh_token");

        mockMvc.perform(post("/api/auth/logout").cookie(freshCookie))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("tomato_refresh_token", 0));

        mockMvc.perform(post("/api/auth/refresh").cookie(freshCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void roleBasedAuthorizationEnforcedAcrossEndpoints() throws Exception {
        MvcResult customerReg = registerCustomer("cust-rbac@example.com", "+919800000030");
        String customerToken = extractAccessToken(customerReg);

        mockMvc.perform(get("/api/customer/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/restaurant/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/rider/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // Bootstrapped admin can access /api/admin/me
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@tomatolive.test",
                                "password", "AdminStrong!Password1"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"))
                .andReturn();
        String adminToken = extractAccessToken(adminLogin);

        mockMvc.perform(get("/api/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Unauthenticated requests fail 401
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passwordResetTokenIsSingleUseAndExpiryChecked() throws Exception {
        registerCustomer("reset@example.com", "+919800000040");
        User user = userRepository.findByEmailIgnoreCase("reset@example.com").orElseThrow();

        // Forgot-password always returns generic success even for unknown emails
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "unknown@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Expired token rejected
        String expiredRaw = tokenHashService.generateOpaqueToken();
        passwordResetTokenRepository.save(new PasswordResetToken(
                user,
                tokenHashService.sha256Hex(expiredRaw),
                Instant.now().minusSeconds(60)
        ));
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", expiredRaw,
                                "newPassword", "NewStrong!Pass2",
                                "confirmPassword", "NewStrong!Pass2"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_TOKEN"));

        // Valid token succeeds once and cannot be reused
        String validRaw = tokenHashService.generateOpaqueToken();
        passwordResetTokenRepository.save(new PasswordResetToken(
                user,
                tokenHashService.sha256Hex(validRaw),
                Instant.now().plusSeconds(600)
        ));

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", validRaw,
                                "newPassword", "NewStrong!Pass2",
                                "confirmPassword", "NewStrong!Pass2"
                        ))))
                .andExpect(status().isOk());

        // Reuse rejected
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", validRaw,
                                "newPassword", "AnotherPass!3",
                                "confirmPassword", "AnotherPass!3"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_TOKEN"));

        // New password works for login
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "reset@example.com",
                                "password", "NewStrong!Pass2"
                        ))))
                .andExpect(status().isOk());
    }

    @Test
    void authHealthEndpointWorks() throws Exception {
        mockMvc.perform(get("/api/auth/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("tomato-live-auth"));
    }

    private MvcResult registerCustomer(String email, String phone) throws Exception {
        String payload = objectMapper.writeValueAsString(Map.of(
                "fullName", "Test Customer",
                "email", email,
                "phoneNumber", phone,
                "password", "StrongPass!1",
                "confirmPassword", "StrongPass!1"
        ));
        return mockMvc.perform(post("/api/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private String extractAccessToken(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("accessToken").asText();
    }
}
