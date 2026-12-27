package com.tomato.payment.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.payment.domain.PaymentMethod;
import com.tomato.payment.service.PaymentService;
import com.tomato.payment.service.PaymentService.OrderPaymentSummaryDto;
import com.tomato.payment.service.PaymentService.PaymentDto;
import com.tomato.payment.service.PaymentService.WebhookProcessResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.context.annotation.Profile;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments", description = "Payment intent initiation, status retrieval, and HMAC-signed webhook ingestion")
public class PaymentController {

    public record CreatePaymentIntentRequest(
            @NotNull(message = "Payment method is required")
            PaymentMethod paymentMethod
    ) {
    }

    public record MockWebhookSimulationRequest(
            boolean succeed
    ) {
    }

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/orders/{orderId}/intent")
    @PreAuthorize("hasRole('CUSTOMER')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Initiate or reuse a payment intent for a customer order")
    public ResponseEntity<ApiResponse<PaymentDto>> createIntent(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreatePaymentIntentRequest request
    ) {
        PaymentDto payment = paymentService.createPaymentIntent(
                user.getId(),
                orderId,
                request.paymentMethod(),
                idempotencyKey
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(payment, "Payment intent created"));
    }

    @GetMapping("/orders/{orderId}")
    @PreAuthorize("hasRole('CUSTOMER')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get payment status and transaction history for a customer order")
    public ResponseEntity<ApiResponse<OrderPaymentSummaryDto>> getOrderPayments(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                paymentService.getOrderPaymentSummary(user.getId(), orderId)
        ));
    }

    @PostMapping("/webhook")
    @Operation(
            summary = "Process signed payment provider webhook",
            description = "Public endpoint verified exclusively using X-Signature: t=<epoch>,v1=<hex> HMAC-SHA256 over '<timestamp>.<rawBody>'."
    )
    public ResponseEntity<ApiResponse<WebhookProcessResult>> handleWebhook(
            @Parameter(description = "HMAC-SHA256 signature header (t=<unix>,v1=<hex>)", required = true)
            @RequestHeader(value = "X-Signature", required = false) String signatureHeader,
            @RequestBody String rawBody
    ) {
        WebhookProcessResult result = paymentService.processSignedWebhook(signatureHeader, rawBody);
        String msg = result.duplicate() ? "Webhook event already processed" : "Webhook processed";
        return ResponseEntity.ok(ApiResponse.ok(result, msg));
    }

    @PostMapping("/orders/{orderId}/mock-complete")
    @Profile("!prod")
    @PreAuthorize("hasRole('CUSTOMER')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "[Dev only] Simulate mock gateway outcome through signed webhook verification",
            description = "Disabled in prod profile. Generates a signed HMAC-SHA256 webhook event and runs it through the exact same verification pipeline as /api/payments/webhook."
    )
    public ResponseEntity<ApiResponse<WebhookProcessResult>> simulateMockOutcome(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID orderId,
            @RequestBody MockWebhookSimulationRequest request
    ) {
        WebhookProcessResult result = paymentService.simulateMockWebhook(
                user.getId(),
                orderId,
                request.succeed()
        );
        return ResponseEntity.ok(ApiResponse.ok(result, "Mock payment event processed via signed webhook"));
    }
}
