package com.tomato.admin.controller;

import com.tomato.admin.service.AdminAnalyticsService;
import com.tomato.admin.service.AdminAuditService;
import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.PageResponse;
import com.tomato.rider.domain.RiderAvailabilityStatus;
import com.tomato.rider.domain.RiderVerificationStatus;
import com.tomato.rider.service.RiderService;
import com.tomato.rider.service.RiderService.RiderDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping("/api/admin/riders")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin Riders", description = "Admin rider fleet listing, verification, and suspension controls")
public class AdminRiderController {

    public record VerificationUpdateRequest(
            @NotNull(message = "Verification status is required")
            RiderVerificationStatus verificationStatus
    ) {
    }

    public record SuspensionUpdateRequest(
            @NotNull(message = "Suspended flag is required")
            Boolean suspended
    ) {
    }

    private final RiderService riderService;
    private final AdminAuditService auditService;
    private final AdminAnalyticsService analyticsService;

    public AdminRiderController(RiderService riderService, AdminAuditService auditService, AdminAnalyticsService analyticsService) {
        this.riderService = riderService;
        this.auditService = auditService;
        this.analyticsService = analyticsService;
    }

    @GetMapping
    @Operation(summary = "List riders with optional availability and verification filters")
    public ResponseEntity<ApiResponse<PageResponse<RiderDto>>> listRiders(
            @RequestParam(required = false) RiderAvailabilityStatus availabilityStatus,
            @RequestParam(required = false) RiderVerificationStatus verificationStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                riderService.listRidersForAdmin(availabilityStatus, verificationStatus, page, size)
        ));
    }

    @PatchMapping("/{id}/verification")
    @Operation(summary = "Update rider identity verification status")
    public ResponseEntity<ApiResponse<RiderDto>> updateVerification(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id,
            @Valid @RequestBody VerificationUpdateRequest request
    ) {
        RiderDto updated = riderService.updateVerificationStatus(id, request.verificationStatus());
        auditService.record(admin.getId(), "RIDER_VERIFICATION_" + updated.verificationStatus(), "RIDER", id, null);
        analyticsService.invalidateCache();
        return ResponseEntity.ok(ApiResponse.ok(updated, "Rider verification updated to " + updated.verificationStatus()));
    }

    @PatchMapping("/{id}/suspension")
    @Operation(summary = "Suspend or reactivate a rider account")
    public ResponseEntity<ApiResponse<RiderDto>> updateSuspension(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id,
            @Valid @RequestBody SuspensionUpdateRequest request
    ) {
        RiderDto updated = riderService.updateSuspension(id, request.suspended());
        auditService.record(admin.getId(), request.suspended() ? "RIDER_SUSPENDED" : "RIDER_REACTIVATED", "RIDER", id, null);
        analyticsService.invalidateCache();
        return ResponseEntity.ok(ApiResponse.ok(updated, request.suspended() ? "Rider suspended" : "Rider reactivated"));
    }
}
