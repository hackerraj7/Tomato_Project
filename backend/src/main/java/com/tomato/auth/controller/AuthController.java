package com.tomato.auth.controller;

import com.tomato.auth.dto.AuthResponseData;
import com.tomato.auth.dto.CustomerRegisterRequest;
import com.tomato.auth.dto.ForgotPasswordRequest;
import com.tomato.auth.dto.LoginRequest;
import com.tomato.auth.dto.ResetPasswordRequest;
import com.tomato.auth.dto.RestaurantRegisterRequest;
import com.tomato.auth.dto.RiderRegisterRequest;
import com.tomato.auth.dto.UserSummaryDto;
import com.tomato.auth.security.AuthCookieService;
import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.auth.security.RateLimitService;
import com.tomato.auth.service.AuthService;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.HealthResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Registration, login, token rotation, logout, profile, and password reset endpoints")
public class AuthController {

    private final AuthService authService;
    private final AuthCookieService authCookieService;
    private final RateLimitService rateLimitService;

    public AuthController(
            AuthService authService,
            AuthCookieService authCookieService,
            RateLimitService rateLimitService
    ) {
        this.authService = authService;
        this.authCookieService = authCookieService;
        this.rateLimitService = rateLimitService;
    }

    @GetMapping("/health")
    @Operation(summary = "Authentication service health check")
    public ResponseEntity<HealthResponse> health() {
        return ResponseEntity.ok(new HealthResponse("UP", "tomato-live-auth"));
    }

    @PostMapping("/register/customer")
    @Operation(summary = "Register a new customer account")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Customer registered"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation error"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email or phone already registered"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Too many registration attempts")
    })
    public ResponseEntity<ApiResponse<AuthResponseData>> registerCustomer(
            @Valid @RequestBody CustomerRegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        String ip = clientIp(httpRequest);
        rateLimitService.checkLimit("register:" + ip, 10, 60);
        AuthService.AuthResult result = authService.registerCustomer(request, userAgent(httpRequest), ip);
        return buildAuthResponse(HttpStatus.CREATED, "Customer registration successful", result);
    }

    @PostMapping("/register/restaurant")
    @Operation(summary = "Register a new restaurant partner account")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Restaurant registered"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation error"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email or phone already registered"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Too many registration attempts")
    })
    public ResponseEntity<ApiResponse<AuthResponseData>> registerRestaurant(
            @Valid @RequestBody RestaurantRegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        String ip = clientIp(httpRequest);
        rateLimitService.checkLimit("register:" + ip, 10, 60);
        AuthService.AuthResult result = authService.registerRestaurant(request, userAgent(httpRequest), ip);
        return buildAuthResponse(HttpStatus.CREATED, "Restaurant registration successful", result);
    }

    @PostMapping("/register/rider")
    @Operation(summary = "Register a new delivery rider account")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Rider registered"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation error"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email or phone already registered"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Too many registration attempts")
    })
    public ResponseEntity<ApiResponse<AuthResponseData>> registerRider(
            @Valid @RequestBody RiderRegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        String ip = clientIp(httpRequest);
        rateLimitService.checkLimit("register:" + ip, 10, 60);
        AuthService.AuthResult result = authService.registerRider(request, userAgent(httpRequest), ip);
        return buildAuthResponse(HttpStatus.CREATED, "Rider registration successful", result);
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email and password")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Login successful"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid credentials"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Account suspended or inactive"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Too many login attempts")
    })
    public ResponseEntity<ApiResponse<AuthResponseData>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        String ip = clientIp(httpRequest);
        rateLimitService.checkLimit("login:" + ip, 15, 60);
        AuthService.AuthResult result = authService.login(request, userAgent(httpRequest), ip);
        return buildAuthResponse(HttpStatus.OK, "Login successful", result);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token cookie and issue a new JWT access token")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Session refreshed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Missing, expired, revoked, or reused refresh token")
    })
    public ResponseEntity<ApiResponse<AuthResponseData>> refresh(HttpServletRequest httpRequest) {
        String ip = clientIp(httpRequest);
        rateLimitService.checkLimit("refresh:" + ip, 30, 60);

        String rawRefreshToken = authCookieService.extractRefreshToken(httpRequest).orElse(null);
        AuthService.AuthResult result = authService.refreshSession(rawRefreshToken, userAgent(httpRequest), ip);
        return buildAuthResponse(HttpStatus.OK, "Session refreshed", result);
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke refresh token family and clear authentication cookie")
    public ResponseEntity<ApiResponse<Void>> logout(HttpServletRequest httpRequest) {
        authCookieService.extractRefreshToken(httpRequest).ifPresent(authService::logout);
        ResponseCookie clearCookie = authCookieService.clearRefreshTokenCookie();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .body(ApiResponse.ok(null, "Logout successful"));
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get the currently authenticated user's profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Profile retrieved"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<ApiResponse<UserSummaryDto>> me(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser
    ) {
        UserSummaryDto profile = authService.getCurrentUserProfile(authenticatedUser.getId());
        return ResponseEntity.ok(ApiResponse.ok(profile, "Profile retrieved"));
    }

    @PostMapping("/forgot-password")
    @Operation(
            summary = "Request a password reset link",
            description = "Always returns a generic success message regardless of whether the email exists."
    )
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        rateLimitService.checkLimit("forgot:" + clientIp(httpRequest), 5, 60);
        authService.requestPasswordReset(request.email());
        return ResponseEntity.ok(ApiResponse.ok(
                null,
                "If an account exists for that email address, a password reset link has been sent."
        ));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Reset password using a single-use reset token")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Password updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid/expired token or weak password")
    })
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        rateLimitService.checkLimit("reset:" + clientIp(httpRequest), 10, 60);
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.ok(
                null,
                "Your password has been reset. Please sign in with your new password."
        ));
    }

    private ResponseEntity<ApiResponse<AuthResponseData>> buildAuthResponse(
            HttpStatus status,
            String message,
            AuthService.AuthResult result
    ) {
        ResponseCookie refreshCookie = authCookieService.createRefreshTokenCookie(result.rawRefreshToken());
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, refreshCookie.toString())
                .body(ApiResponse.ok(result.data(), message));
    }

    private String userAgent(HttpServletRequest request) {
        return request.getHeader(HttpHeaders.USER_AGENT);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
