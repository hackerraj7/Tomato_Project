package com.tomato.order.controller;

import com.tomato.auth.domain.UserRole;
import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.PageResponse;
import com.tomato.common.exception.AppException;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.service.OrderLifecycleService;
import com.tomato.order.service.OrderService;
import com.tomato.order.service.OrderService.OrderDto;
import com.tomato.order.service.OrderService.OrderStatusHistoryDto;
import com.tomato.order.service.OrderService.OrderSummaryDto;
import com.tomato.rider.service.RiderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Orders", description = "Customer order placement, lifecycle visibility, status history, and cancellation")
public class OrderController {

    public record CreateOrderRequest(
            @NotNull(message = "Delivery address ID is required")
            UUID deliveryAddressId,
            @Size(max = 500, message = "Special instructions must not exceed 500 characters")
            String specialInstructions
    ) {
    }

    public record CancelOrderRequest(
            @Size(max = 400, message = "Cancellation reason must not exceed 400 characters")
            String reason
    ) {
    }

    public record OrderStatusRequest(
            @NotNull(message = "Target status is required")
            OrderStatus status,
            @Size(max = 400, message = "Reason must not exceed 400 characters")
            String reason
    ) {
    }

    private final OrderService orderService;
    private final OrderLifecycleService lifecycleService;
    private final RiderService riderService;

    public OrderController(
            OrderService orderService,
            OrderLifecycleService lifecycleService,
            RiderService riderService
    ) {
        this.orderService = orderService;
        this.lifecycleService = lifecycleService;
        this.riderService = riderService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Place a new order from the customer's active cart",
            description = "Requires an Idempotency-Key header. Computes totals server-side and creates immutable item & address snapshots with initial PLACED status."
    )
    public ResponseEntity<ApiResponse<OrderDto>> createOrder(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Parameter(description = "Client-generated unique key preventing duplicate orders", required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        OrderDto created = orderService.createOrder(
                user.getId(),
                request.deliveryAddressId(),
                request.specialInstructions(),
                idempotencyKey
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Order created successfully"));
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "List paginated order history for the authenticated customer")
    public ResponseEntity<ApiResponse<PageResponse<OrderSummaryDto>>> listMyOrders(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(orderService.listMyOrders(user.getId(), page, size)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Get order confirmation, lifecycle timestamps, and item snapshots for a customer order")
    public ResponseEntity<ApiResponse<OrderDto>> getMyOrder(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(orderService.getMyOrder(user.getId(), id)));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Get chronological status transition history for a customer order")
    public ResponseEntity<ApiResponse<List<OrderStatusHistoryDto>>> getMyOrderHistory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(lifecycleService.getCustomerOrderHistory(user.getId(), id)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Cancel a PLACED customer order",
            description = "Customers can cancel orders only while in PLACED status. Paid cancellations flag refundRequired=true without marking payment REFUNDED."
    )
    public ResponseEntity<ApiResponse<OrderDto>> cancelMyOrder(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) CancelOrderRequest request
    ) {
        String reason = request != null ? request.reason() : null;
        OrderDto updated = lifecycleService.cancelCustomerOrder(user.getId(), id, reason);
        return ResponseEntity.ok(ApiResponse.ok(updated, "Order cancelled"));
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'RESTAURANT', 'RIDER')")
    @Operation(
            summary = "Transition order status via unified lifecycle endpoint",
            description = "Delegates strictly to role-validated state machine transitions: RESTAURANT (ACCEPTED, PREPARING, READY, CANCELLED), RIDER (PICKED_UP, DELIVERED), CUSTOMER (CANCELLED while PLACED)."
    )
    public ResponseEntity<ApiResponse<OrderDto>> transitionStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @Valid @RequestBody OrderStatusRequest request
    ) {
        UserRole role = user.getRole();
        OrderDto updated;
        if (role == UserRole.RESTAURANT) {
            updated = lifecycleService.updateRestaurantOrderStatus(user.getId(), id, request.status(), request.reason());
        } else if (role == UserRole.RIDER && request.status() == OrderStatus.PICKED_UP) {
            updated = riderService.confirmOrderPickup(user.getId(), id);
        } else if (role == UserRole.RIDER && request.status() == OrderStatus.DELIVERED) {
            updated = riderService.confirmOrderDelivery(user.getId(), id);
        } else if (role == UserRole.CUSTOMER && request.status() == OrderStatus.CANCELLED) {
            updated = lifecycleService.cancelCustomerOrder(user.getId(), id, request.reason());
        } else {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "Role " + role + " is not permitted to transition order to " + request.status()
            );
        }
        return ResponseEntity.ok(ApiResponse.ok(updated, "Order status updated to " + updated.status()));
    }
}
