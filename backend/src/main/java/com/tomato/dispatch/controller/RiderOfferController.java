package com.tomato.dispatch.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.dispatch.service.DispatchService;
import com.tomato.dispatch.service.DispatchService.AcceptOfferResult;
import com.tomato.dispatch.service.DispatchService.OfferViewDto;
import com.tomato.dispatch.service.DispatchService.OffersResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/riders/{id}/offers")
@PreAuthorize("hasRole('RIDER')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Rider Offers", description = "Atomic dispatch offer retrieval, acceptance, and decline APIs")
public class RiderOfferController {

    private final DispatchService dispatchService;

    public RiderOfferController(DispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    @GetMapping
    @Operation(
            summary = "Get active non-expired delivery offers for the authenticated rider",
            description = "Returns top-level { \"offers\": [ { \"offer_id\": \"...\", \"order_id\": \"...\" } ] } contract."
    )
    public ResponseEntity<OffersResponse> getOffers(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(dispatchService.getRiderPendingOffers(user.getId(), id));
    }

    @PostMapping("/{offerId}/accept")
    @Operation(
            summary = "Atomically accept a delivery offer",
            description = "Locks rider, offer, order, and dispatch job in deterministic order. Rejects expired, duplicate, unauthorized, or over-capacity accepts with 403/409."
    )
    public ResponseEntity<ApiResponse<AcceptOfferResult>> acceptOffer(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @PathVariable UUID offerId
    ) {
        AcceptOfferResult result = dispatchService.acceptOffer(user.getId(), id, offerId);
        return ResponseEntity.ok(ApiResponse.ok(result, "Offer accepted and order assigned"));
    }

    @PostMapping("/{offerId}/decline")
    @Operation(
            summary = "Decline a pending delivery offer",
            description = "Marks offer DECLINED and immediately triggers search for the next eligible rider."
    )
    public ResponseEntity<ApiResponse<OfferViewDto>> declineOffer(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @PathVariable UUID offerId
    ) {
        OfferViewDto declined = dispatchService.declineOffer(user.getId(), id, offerId);
        return ResponseEntity.ok(ApiResponse.ok(declined, "Offer declined"));
    }
}
