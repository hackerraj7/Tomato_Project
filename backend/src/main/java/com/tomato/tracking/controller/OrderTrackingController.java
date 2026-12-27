package com.tomato.tracking.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.tracking.dto.TrackingDtos.EtaResponse;
import com.tomato.tracking.dto.TrackingDtos.TrackingSnapshotDto;
import com.tomato.tracking.service.OrderTrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders/{orderId}")
@PreAuthorize("hasAnyRole('CUSTOMER', 'RIDER', 'ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Live Tracking & ETA", description = "Server-Sent Events (SSE) live order tracking and distance-based delivery ETA")
public class OrderTrackingController {

    private final OrderTrackingService trackingService;

    public OrderTrackingController(OrderTrackingService trackingService) {
        this.trackingService = trackingService;
    }

    @GetMapping(value = "/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(
            summary = "Subscribe to real-time SSE tracking events for an order",
            description = "Authorized for order owner, assigned rider, or ADMIN. Streams tracking_snapshot, order_status, rider_assigned, rider_location, eta_updated, heartbeat, and tracking_ended events."
    )
    public SseEmitter trackOrder(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return trackingService.openTrackingStream(user, orderId);
    }

    @GetMapping("/tracking/snapshot")
    @Operation(summary = "Fetch a fresh tracking snapshot for SSE reconnect recovery")
    public ResponseEntity<ApiResponse<TrackingSnapshotDto>> getSnapshot(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(trackingService.getSnapshot(user, orderId)));
    }

    @GetMapping("/eta")
    @Operation(
            summary = "Get distance-based delivery ETA estimate for an order",
            description = "Uses Haversine distance with configurable road factor and average urban speed. Clearly indicates unavailable ETA when GPS coordinates are missing or stale."
    )
    public ResponseEntity<ApiResponse<EtaResponse>> getEta(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(trackingService.getEta(user, orderId)));
    }
}
