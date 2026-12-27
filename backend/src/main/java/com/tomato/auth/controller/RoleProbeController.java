package com.tomato.auth.controller;

import com.tomato.auth.dto.UserSummaryDto;
import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.auth.service.AuthService;
import com.tomato.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Role-scoped profile verification endpoints enforcing backend RBAC boundaries
 * for all four Tomato Live user roles. Domain endpoints extend these prefixes in Phases 3–11.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Role Access", description = "Role-protected profile endpoints validating RBAC enforcement")
@SecurityRequirement(name = "bearerAuth")
public class RoleProbeController {

    private final AuthService authService;

    public RoleProbeController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/customer/me")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Customer-only profile access")
    public ResponseEntity<ApiResponse<UserSummaryDto>> customerMe(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authService.getCurrentUserProfile(user.getId())));
    }

    @GetMapping("/restaurant/me")
    @PreAuthorize("hasRole('RESTAURANT')")
    @Operation(summary = "Restaurant-only profile access")
    public ResponseEntity<ApiResponse<UserSummaryDto>> restaurantMe(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authService.getCurrentUserProfile(user.getId())));
    }

    @GetMapping("/rider/me")
    @PreAuthorize("hasRole('RIDER')")
    @Operation(summary = "Rider-only profile access")
    public ResponseEntity<ApiResponse<UserSummaryDto>> riderMe(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authService.getCurrentUserProfile(user.getId())));
    }

    @GetMapping("/admin/me")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Admin-only profile access")
    public ResponseEntity<ApiResponse<UserSummaryDto>> adminMe(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authService.getCurrentUserProfile(user.getId())));
    }
}
