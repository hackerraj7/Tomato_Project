package com.tomato.dispatch.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.dispatch.service.DispatchService;
import com.tomato.dispatch.service.DispatchService.RestaurantDispatchStatusDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/restaurants/me/orders/{orderId}/dispatch")
@PreAuthorize("hasRole('RESTAURANT')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Restaurant Dispatch Status", description = "Restaurant visibility into READY order dispatch progress")
public class RestaurantDispatchController {

    private final DispatchService dispatchService;

    public RestaurantDispatchController(DispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    @GetMapping
    @Operation(summary = "Check dispatch status (WAITING, SEARCHING, OFFERED, ASSIGNED, EXHAUSTED) for an order")
    public ResponseEntity<ApiResponse<RestaurantDispatchStatusDto>> getDispatchStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                dispatchService.getRestaurantOrderDispatchStatus(user.getId(), orderId)
        ));
    }
}
