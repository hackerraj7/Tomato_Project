package com.tomato.admin.controller;

import com.tomato.admin.service.AdminAnalyticsService;
import com.tomato.admin.service.AdminAuditService;
import com.tomato.admin.service.AdminRestaurantService;
import com.tomato.admin.service.AdminRestaurantService.AdminRestaurantDetailDto;
import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.PageResponse;
import com.tomato.restaurant.domain.ApprovalStatus;
import com.tomato.restaurant.dto.RestaurantDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/restaurants")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin Restaurants", description = "Restaurant application approval, suspension, and catalog inspection")
public class AdminRestaurantController {

    public record ApprovalUpdateRequest(
            @NotNull(message = "Approval status is required")
            ApprovalStatus approvalStatus,
            @Size(max = 500)
            String notes
    ) {
    }

    public record ActiveStatusRequest(
            @NotNull(message = "Active flag is required")
            Boolean isActive,
            @Size(max = 500)
            String reason
    ) {
    }

    private final AdminRestaurantService adminRestaurantService;
    private final AdminAuditService auditService;
    private final AdminAnalyticsService analyticsService;

    public AdminRestaurantController(AdminRestaurantService adminRestaurantService, AdminAuditService auditService, AdminAnalyticsService analyticsService) {
        this.adminRestaurantService = adminRestaurantService;
        this.auditService = auditService;
        this.analyticsService = analyticsService;
    }

    @GetMapping
    @Operation(summary = "List all restaurants for admin review with filters and pagination")
    public ResponseEntity<ApiResponse<PageResponse<RestaurantDto>>> listRestaurants(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) ApprovalStatus approvalStatus,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String search
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminRestaurantService.listRestaurants(page, size, approvalStatus, city, search)
        ));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get full restaurant detail, menu items, and audit history")
    public ResponseEntity<ApiResponse<AdminRestaurantDetailDto>> getDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(adminRestaurantService.getRestaurantDetail(id)));
    }

    @PatchMapping("/{id}/approval")
    @Operation(summary = "Approve, reject, suspend, or return a restaurant to pending status")
    public ResponseEntity<ApiResponse<RestaurantDto>> updateApproval(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser admin,
            @Valid @RequestBody ApprovalUpdateRequest request
    ) {
        RestaurantDto updated = adminRestaurantService.updateApprovalStatus(
                id, admin.getId(), request.approvalStatus(), request.notes()
        );
        auditService.record(admin.getId(), "RESTAURANT_" + updated.approvalStatus(), "RESTAURANT", id, request.notes());
        analyticsService.invalidateCache();
        return ResponseEntity.ok(ApiResponse.ok(updated, "Approval status updated to " + updated.approvalStatus()));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Activate or deactivate a restaurant")
    public ResponseEntity<ApiResponse<RestaurantDto>> updateActiveStatus(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser admin,
            @Valid @RequestBody ActiveStatusRequest request
    ) {
        RestaurantDto updated = adminRestaurantService.updateActiveStatus(
                id, admin.getId(), request.isActive(), request.reason()
        );
        auditService.record(admin.getId(), request.isActive() ? "RESTAURANT_REACTIVATED" : "RESTAURANT_DEACTIVATED", "RESTAURANT", id, request.reason());
        analyticsService.invalidateCache();
        return ResponseEntity.ok(ApiResponse.ok(updated, "Restaurant status updated"));
    }
}
