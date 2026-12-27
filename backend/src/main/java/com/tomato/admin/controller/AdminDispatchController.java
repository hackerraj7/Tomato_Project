package com.tomato.admin.controller;

import com.tomato.admin.service.AdminAnalyticsService;
import com.tomato.admin.service.AdminAuditService;
import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.PageResponse;
import com.tomato.dispatch.domain.DispatchJob;
import com.tomato.dispatch.domain.DispatchJobStatus;
import com.tomato.dispatch.service.DispatchService;
import com.tomato.dispatch.service.DispatchService.AcceptOfferResult;
import com.tomato.dispatch.service.DispatchService.DispatchJobDetailDto;
import com.tomato.dispatch.service.DispatchService.DispatchMetricsDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/dispatch")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin Dispatch", description = "Dispatch monitoring, attempt audit trail, metrics, retry, and atomic manual rider assignment")
public class AdminDispatchController {

    public record ManualAssignRequest(
            @NotNull(message = "Rider ID is required")
            UUID riderId,
            String reason
    ) {
    }

    private final DispatchService dispatchService;
    private final AdminAuditService auditService;
    private final AdminAnalyticsService analyticsService;

    public AdminDispatchController(
            DispatchService dispatchService,
            AdminAuditService auditService,
            AdminAnalyticsService analyticsService
    ) {
        this.dispatchService = dispatchService;
        this.auditService = auditService;
        this.analyticsService = analyticsService;
    }

    @GetMapping("/metrics")
    @Operation(summary = "Get live dispatch job and offer outcome metrics")
    public ResponseEntity<ApiResponse<DispatchMetricsDto>> getMetrics() {
        return ResponseEntity.ok(ApiResponse.ok(dispatchService.getMetrics()));
    }

    @GetMapping("/jobs")
    @Operation(summary = "List dispatch jobs with attempts and offers")
    public ResponseEntity<ApiResponse<PageResponse<DispatchJobDetailDto>>> listJobs(
            @RequestParam(required = false) DispatchJobStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dispatchService.listJobsForAdmin(status, page, size)));
    }

    @GetMapping("/jobs/{jobId}")
    @Operation(summary = "Get a single dispatch job detail and full attempt history")
    public ResponseEntity<ApiResponse<DispatchJobDetailDto>> getJob(@PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.ok(dispatchService.getJobDetailForAdmin(jobId)));
    }

    @PostMapping("/outbox/{outboxId}/retry")
    @Operation(summary = "Safely reset and retry a failed or dead-letter dispatch outbox event")
    public ResponseEntity<ApiResponse<Void>> retryOutbox(@PathVariable UUID outboxId) {
        dispatchService.retryOutboxEvent(outboxId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Outbox event queued and retried"));
    }

    @PostMapping("/orders/{orderId}/retry")
    @Operation(summary = "Reset and retry automatic dispatch for an unassigned READY order")
    public ResponseEntity<ApiResponse<DispatchJobDetailDto>> retryOrderDispatch(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID orderId
    ) {
        DispatchJob job = dispatchService.retryDispatchForOrder(orderId);
        auditService.record(admin.getId(), "DISPATCH_RETRY", "ORDER", orderId, "Triggered automatic dispatch retry");
        analyticsService.invalidateCache();
        return ResponseEntity.ok(ApiResponse.ok(
                dispatchService.getJobDetailForAdmin(job.getId()),
                job.getStatus() == DispatchJobStatus.OFFERED
                        ? "Offer sent to closest online rider"
                        : "Dispatch retried (status: " + job.getStatus() + ")"
        ));
    }

    @PostMapping("/orders/{orderId}/assign")
    @Operation(summary = "Atomically assign a READY unassigned order to a verified rider with capacity")
    public ResponseEntity<ApiResponse<AcceptOfferResult>> manualAssignRider(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID orderId,
            @Valid @RequestBody ManualAssignRequest request
    ) {
        AcceptOfferResult result = dispatchService.assignRiderManually(orderId, request.riderId(), admin.getId());
        auditService.record(
                admin.getId(),
                "ADMIN_MANUAL_ASSIGN",
                "ORDER",
                orderId,
                request.reason() != null && !request.reason().isBlank()
                        ? request.reason()
                        : "Assigned rider " + request.riderId()
        );
        analyticsService.invalidateCache();
        return ResponseEntity.ok(ApiResponse.ok(result, "Order assigned to rider atomically"));
    }
}
