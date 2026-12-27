package com.tomato.order.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.PageResponse;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.service.OrderLifecycleService;
import com.tomato.order.service.OrderService.OrderDto;
import com.tomato.order.service.OrderService.OrderStatusHistoryDto;
import com.tomato.order.service.OrderService.OrderSummaryDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/restaurants/me/orders")
@PreAuthorize("hasRole('RESTAURANT')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Restaurant Orders", description = "Restaurant kitchen queue, acceptance, rejection, preparation, and ready transitions")
public class RestaurantOrderController {

    public record RejectOrderRequest(
            @NotBlank(message = "Rejection reason is required")
            @Size(max = 400, message = "Rejection reason must not exceed 400 characters")
            String reason
    ) {
    }

    public record UpdateOrderStatusRequest(
            @NotNull(message = "Target status is required")
            OrderStatus status,
            @Size(max = 400, message = "Reason must not exceed 400 characters")
            String reason
    ) {
    }

    private final OrderLifecycleService lifecycleService;

    public RestaurantOrderController(OrderLifecycleService lifecycleService) {
        this.lifecycleService = lifecycleService;
    }

    @GetMapping
    @Operation(summary = "List paginated orders for the authenticated restaurant owner")
    public ResponseEntity<ApiResponse<PageResponse<OrderSummaryDto>>> listOrders(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Parameter(description = "Optional status filter (repeat param or comma-separated)")
            @RequestParam(required = false) List<OrderStatus> status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                lifecycleService.listRestaurantOrders(user.getId(), status, page, size)
        ));
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Get full details and item snapshots for an order belonging to the restaurant")
    public ResponseEntity<ApiResponse<OrderDto>> getOrder(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                lifecycleService.getRestaurantOrder(user.getId(), orderId)
        ));
    }

    @GetMapping("/{orderId}/history")
    @Operation(summary = "Get chronological status history for an order belonging to the restaurant")
    public ResponseEntity<ApiResponse<List<OrderStatusHistoryDto>>> getOrderHistory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                lifecycleService.getRestaurantOrderHistory(user.getId(), orderId)
        ));
    }

    @PostMapping("/{orderId}/accept")
    @Operation(
            summary = "Accept a paid PLACED order",
            description = "Transitions PLACED -> ACCEPTED using a pessimistic row lock. Requires paymentStatus == SUCCEEDED."
    )
    public ResponseEntity<ApiResponse<OrderDto>> acceptOrder(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        OrderDto updated = lifecycleService.acceptOrder(user.getId(), orderId);
        return ResponseEntity.ok(ApiResponse.ok(updated, "Order accepted"));
    }

    @PostMapping("/{orderId}/reject")
    @Operation(
            summary = "Reject an order with a mandatory reason",
            description = "Transitions PLACED/ACCEPTED/PREPARING -> CANCELLED. Flags refundRequired=true if already paid without marking payment REFUNDED."
    )
    public ResponseEntity<ApiResponse<OrderDto>> rejectOrder(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId,
            @Valid @RequestBody RejectOrderRequest request
    ) {
        OrderDto updated = lifecycleService.rejectOrder(user.getId(), orderId, request.reason());
        return ResponseEntity.ok(ApiResponse.ok(updated, "Order rejected"));
    }

    @PatchMapping("/{orderId}/status")
    @Operation(
            summary = "Transition order status (PREPARING, READY, or CANCELLED)",
            description = "Validates allowed transitions server-side: PLACED -> ACCEPTED -> (PREPARING ->) READY. Core rider transitions (PICKED_UP, DELIVERED) are forbidden for restaurants."
    )
    public ResponseEntity<ApiResponse<OrderDto>> updateStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId,
            @Valid @RequestBody UpdateOrderStatusRequest request
    ) {
        OrderDto updated = lifecycleService.updateRestaurantOrderStatus(
                user.getId(),
                orderId,
                request.status(),
                request.reason()
        );
        return ResponseEntity.ok(ApiResponse.ok(updated, "Order status updated to " + updated.status()));
    }
}
