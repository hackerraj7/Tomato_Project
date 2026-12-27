package com.tomato.rider.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.PageResponse;
import com.tomato.order.service.OrderService.OrderDto;
import com.tomato.order.service.OrderService.OrderSummaryDto;
import com.tomato.rider.domain.RiderAvailabilityStatus;
import com.tomato.rider.domain.RiderVehicleType;
import com.tomato.rider.service.RiderService;
import com.tomato.rider.service.RiderService.CreateOrUpdateRiderProfileRequest;
import com.tomato.rider.service.RiderService.LocationUpdateRequest;
import com.tomato.rider.service.RiderService.RiderDto;
import com.tomato.rider.service.RiderService.RiderLocationDto;
import com.tomato.rider.service.RiderService.UpdateAvailabilityRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/riders")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Riders & GPS", description = "Rider profile management, shift availability, and GPS location ingestion")
public class RiderController {

    public record RiderProfilePayload(
            @NotNull(message = "Vehicle type is required")
            RiderVehicleType vehicleType,
            @NotBlank(message = "Vehicle registration number is required")
            @Size(max = 40, message = "Registration number must not exceed 40 characters")
            String vehicleRegistrationNumber,
            @Min(value = 1, message = "Capacity must be at least 1")
            @Max(value = 10, message = "Capacity must not exceed 10")
            Integer maxOrderCapacity
    ) {
    }

    public record AvailabilityPayload(
            @NotNull(message = "Availability status is required")
            RiderAvailabilityStatus availabilityStatus,
            Boolean hasLocationPermission,
            Double latitude,
            Double longitude,
            Double accuracy
    ) {
    }

    public record LocationPayload(
            @NotNull(message = "Latitude is required")
            Double latitude,
            @NotNull(message = "Longitude is required")
            Double longitude,
            Double accuracy,
            Double speed,
            Double heading,
            Instant timestamp
    ) {
    }

    private final RiderService riderService;

    public RiderController(RiderService riderService) {
        this.riderService = riderService;
    }

    @PostMapping("/me/profile")
    @PreAuthorize("hasRole('RIDER')")
    @Operation(summary = "Create rider profile for the authenticated RIDER user")
    public ResponseEntity<ApiResponse<RiderDto>> createMyProfile(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody RiderProfilePayload payload
    ) {
        RiderDto created = riderService.createProfile(
                user.getId(),
                new CreateOrUpdateRiderProfileRequest(
                        payload.vehicleType(),
                        payload.vehicleRegistrationNumber(),
                        payload.maxOrderCapacity()
                )
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Rider profile created"));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('RIDER')")
    @Operation(summary = "Get the authenticated rider's profile, effective availability, and latest location")
    public ResponseEntity<ApiResponse<RiderDto>> getMyProfile(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(riderService.getMyProfile(user.getId())));
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('RIDER')")
    @Operation(summary = "Update the authenticated rider's vehicle details and carrying capacity")
    public ResponseEntity<ApiResponse<RiderDto>> updateMyProfile(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody RiderProfilePayload payload
    ) {
        RiderDto updated = riderService.updateMyProfile(
                user.getId(),
                new CreateOrUpdateRiderProfileRequest(
                        payload.vehicleType(),
                        payload.vehicleRegistrationNumber(),
                        payload.maxOrderCapacity()
                )
        );
        return ResponseEntity.ok(ApiResponse.ok(updated, "Rider profile updated"));
    }

    @PatchMapping("/me/availability")
    @PreAuthorize("hasRole('RIDER')")
    @Operation(
            summary = "Switch rider availability (OFFLINE, AVAILABLE, BUSY)",
            description = "Going AVAILABLE requires location permission and rejects suspended riders or riders with active assigned orders."
    )
    public ResponseEntity<ApiResponse<RiderDto>> updateAvailability(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AvailabilityPayload payload
    ) {
        RiderDto updated = riderService.updateMyAvailability(
                user.getId(),
                new UpdateAvailabilityRequest(
                        payload.availabilityStatus(),
                        payload.hasLocationPermission(),
                        payload.latitude(),
                        payload.longitude(),
                        payload.accuracy()
                )
        );
        return ResponseEntity.ok(ApiResponse.ok(updated, "Availability updated to " + updated.availabilityStatus()));
    }

    @GetMapping("/me/orders")
    @PreAuthorize("hasRole('RIDER')")
    @Operation(summary = "List paginated orders assigned to the authenticated rider")
    public ResponseEntity<ApiResponse<PageResponse<OrderSummaryDto>>> getMyOrders(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(riderService.getMyAssignedOrders(user.getId(), page, size)));
    }

    @PostMapping("/me/orders/{orderId}/pickup")
    @PreAuthorize("hasRole('RIDER')")
    @Operation(summary = "Confirm order pickup (READY -> PICKED_UP) via Phase 6 state machine")
    public ResponseEntity<ApiResponse<OrderDto>> confirmPickup(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                riderService.confirmOrderPickup(user.getId(), orderId),
                "Order marked PICKED_UP"
        ));
    }

    @PostMapping("/me/orders/{orderId}/deliver")
    @PreAuthorize("hasRole('RIDER')")
    @Operation(summary = "Confirm order delivery (PICKED_UP -> DELIVERED) via Phase 6 state machine")
    public ResponseEntity<ApiResponse<OrderDto>> confirmDelivery(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                riderService.confirmOrderDelivery(user.getId(), orderId),
                "Order marked DELIVERED"
        ));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve permitted rider information (restricted to the rider themself or ADMIN)")
    public ResponseEntity<ApiResponse<RiderDto>> getRider(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(riderService.getPermittedRiderInfo(user, id)));
    }

    @PostMapping("/{id}/location")
    @PreAuthorize("hasRole('RIDER')")
    @Operation(
            summary = "Ingest rider GPS location update",
            description = "Validates coordinates (-90..90, -180..180), accuracy, speed, heading, freshness window (60s), and rejects out-of-order timestamps. Ownership enforced strictly."
    )
    public ResponseEntity<ApiResponse<RiderLocationDto>> updateLocation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @Valid @RequestBody LocationPayload payload
    ) {
        RiderLocationDto saved = riderService.ingestLocation(
                user.getId(),
                id,
                new LocationUpdateRequest(
                        payload.latitude(),
                        payload.longitude(),
                        payload.accuracy(),
                        payload.speed(),
                        payload.heading(),
                        payload.timestamp()
                )
        );
        return ResponseEntity.ok(ApiResponse.ok(saved, "Location updated"));
    }
}
