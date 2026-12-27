package com.tomato.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.auth.security.TokenHashService;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.domain.PaymentStatus;
import com.tomato.order.repository.OrderRepository;
import com.tomato.payment.domain.Payment;
import com.tomato.payment.domain.PaymentMethod;
import com.tomato.payment.domain.PaymentRecordStatus;
import com.tomato.payment.domain.PaymentWebhookEvent;
import com.tomato.payment.provider.PaymentProvider;
import com.tomato.payment.repository.PaymentRepository;
import com.tomato.payment.repository.PaymentWebhookEventRepository;
import com.tomato.payment.security.WebhookSignatureVerifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    public record PaymentDto(
            UUID id,
            UUID orderId,
            String provider,
            String providerPaymentId,
            PaymentMethod paymentMethod,
            BigDecimal amount,
            String currency,
            PaymentRecordStatus status,
            String failureReason,
            Instant paidAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static PaymentDto from(Payment p) {
            return new PaymentDto(
                    p.getId(),
                    p.getOrderId(),
                    p.getProvider(),
                    p.getProviderPaymentId(),
                    p.getPaymentMethod(),
                    p.getAmount(),
                    p.getCurrency(),
                    p.getStatus(),
                    p.getFailureReason(),
                    p.getPaidAt(),
                    p.getCreatedAt(),
                    p.getUpdatedAt()
            );
        }
    }

    public record OrderPaymentSummaryDto(
            UUID orderId,
            String orderNumber,
            PaymentStatus orderPaymentStatus,
            BigDecimal orderTotal,
            String currency,
            boolean eligibleForRestaurantAcceptance,
            PaymentDto latestPayment,
            List<PaymentDto> transactions
    ) {
    }

    public record WebhookProcessResult(
            boolean duplicate,
            String eventId,
            String eventType,
            UUID orderId,
            String status
    ) {
    }

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final PaymentProvider paymentProvider;
    private final WebhookSignatureVerifier signatureVerifier;
    private final TokenHashService tokenHashService;
    private final ObjectMapper objectMapper;
    private final String defaultCurrency;

    public PaymentService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            PaymentWebhookEventRepository webhookEventRepository,
            PaymentProvider paymentProvider,
            WebhookSignatureVerifier signatureVerifier,
            TokenHashService tokenHashService,
            ObjectMapper objectMapper,
            @Value("${app.payment.currency:INR}") String defaultCurrency
    ) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.paymentProvider = paymentProvider;
        this.signatureVerifier = signatureVerifier;
        this.tokenHashService = tokenHashService;
        this.objectMapper = objectMapper;
        this.defaultCurrency = defaultCurrency;
    }

    @Transactional
    public PaymentDto createPaymentIntent(
            UUID customerId,
            UUID orderId,
            PaymentMethod method,
            String idempotencyKey
    ) {
        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        if (order.getPaymentStatus() == PaymentStatus.SUCCEEDED
                || order.getPaymentStatus() == PaymentStatus.PAID) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ORDER_ALREADY_PAID",
                    "This order has already been paid."
            );
        }

        String normalizedKey = idempotencyKey != null && !idempotencyKey.isBlank()
                ? idempotencyKey.trim()
                : null;

        if (normalizedKey != null) {
            var existingByKey = paymentRepository.findByOrderIdAndIdempotencyKey(orderId, normalizedKey);
            if (existingByKey.isPresent()) {
                return PaymentDto.from(existingByKey.get());
            }
        }

        // Reuse active PENDING payment attempt to avoid accidental duplicate intents
        var latest = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId);
        if (latest.isPresent() && latest.get().getStatus() == PaymentRecordStatus.PENDING) {
            return PaymentDto.from(latest.get());
        }

        BigDecimal authoritativeAmount = order.getTotal().setScale(2, RoundingMode.HALF_UP);
        PaymentProvider.ProviderIntent providerIntent = paymentProvider.createPaymentIntent(
                order.getId(),
                authoritativeAmount,
                defaultCurrency,
                method
        );

        Payment payment = new Payment(
                order.getId(),
                customerId,
                providerIntent.providerName(),
                providerIntent.providerPaymentId(),
                method,
                authoritativeAmount,
                defaultCurrency,
                normalizedKey
        );

        try {
            return PaymentDto.from(paymentRepository.saveAndFlush(payment));
        } catch (DataIntegrityViolationException ex) {
            if (normalizedKey != null) {
                return paymentRepository.findByOrderIdAndIdempotencyKey(orderId, normalizedKey)
                        .map(PaymentDto::from)
                        .orElseThrow(() -> ex);
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public OrderPaymentSummaryDto getOrderPaymentSummary(UUID customerId, UUID orderId) {
        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        List<PaymentDto> transactions = paymentRepository.findByOrderIdOrderByCreatedAtDesc(orderId)
                .stream()
                .map(PaymentDto::from)
                .toList();

        PaymentDto latest = transactions.isEmpty() ? null : transactions.getFirst();
        boolean eligible = order.getPaymentStatus() == PaymentStatus.SUCCEEDED
                || order.getPaymentStatus() == PaymentStatus.PAID;

        return new OrderPaymentSummaryDto(
                order.getId(),
                order.getOrderNumber(),
                order.getPaymentStatus(),
                order.getTotal(),
                defaultCurrency,
                eligible,
                latest,
                transactions
        );
    }

    @Transactional
    public WebhookProcessResult processSignedWebhook(String signatureHeader, String rawBody) {
        // 1. Always verify HMAC-SHA256 signature & timestamp freshness on exact raw bytes
        signatureVerifier.verify(signatureHeader, rawBody);

        // 2. Parse event payload
        JsonNode root;
        try {
            root = objectMapper.readTree(rawBody);
        } catch (Exception ex) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_WEBHOOK_JSON", "Malformed webhook JSON payload.");
        }

        String eventId = root.path("id").asText("").trim();
        String eventType = root.path("type").asText("").trim();
        JsonNode data = root.path("data");

        if (eventId.isEmpty() || eventType.isEmpty() || data.isMissingNode()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_WEBHOOK_PAYLOAD",
                    "Webhook payload must include id, type, and data."
            );
        }

        // 3. Idempotency check (fast path)
        if (webhookEventRepository.existsByEventId(eventId)) {
            log.info("Ignoring duplicate payment webhook eventId={}", eventId);
            return new WebhookProcessResult(true, eventId, eventType, null, "DUPLICATE_IGNORED");
        }

        String orderIdText = data.hasNonNull("order_id")
                ? data.get("order_id").asText()
                : data.path("orderId").asText("");
        if (orderIdText.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MISSING_ORDER_ID", "Webhook data must include order_id.");
        }

        UUID orderId;
        try {
            orderId = UUID.fromString(orderIdText.trim());
        } catch (IllegalArgumentException ex) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_ORDER_ID", "Invalid order_id UUID format.");
        }

        if (!data.hasNonNull("amount")) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MISSING_AMOUNT", "Webhook data must include amount.");
        }

        BigDecimal webhookAmount;
        try {
            webhookAmount = new BigDecimal(data.get("amount").asText()).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", "Invalid webhook payment amount.");
        }

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        // Re-check idempotency after acquiring row lock so concurrent duplicate webhooks return 200 cleanly
        if (webhookEventRepository.existsByEventId(eventId)) {
            log.info("Ignoring concurrent duplicate payment webhook eventId={}", eventId);
            return new WebhookProcessResult(true, eventId, eventType, orderId, "DUPLICATE_IGNORED");
        }

        // 4. Authoritative server-side amount verification using BigDecimal.compareTo
        BigDecimal expectedTotal = order.getTotal().setScale(2, RoundingMode.HALF_UP);
        if (webhookAmount.compareTo(expectedTotal) != 0) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "PAYMENT_AMOUNT_MISMATCH",
                    "Payment amount does not match order total."
            );
        }

        // 5. Persist unique event_id BEFORE mutating payment/order to guard concurrent duplicate races
        String payloadHash = tokenHashService.sha256Hex(rawBody);
        try {
            webhookEventRepository.saveAndFlush(new PaymentWebhookEvent(
                    eventId,
                    eventType,
                    orderId,
                    webhookAmount,
                    payloadHash,
                    "PROCESSED"
            ));
        } catch (DataIntegrityViolationException ex) {
            log.info("Concurrent duplicate webhook eventId={} detected and safely ignored.", eventId);
            return new WebhookProcessResult(true, eventId, eventType, orderId, "DUPLICATE_IGNORED");
        }

        Instant now = Instant.now();
        Payment payment = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseGet(() -> paymentRepository.save(new Payment(
                        order.getId(),
                        order.getCustomerId(),
                        "WEBHOOK",
                        "wh_" + eventId,
                        PaymentMethod.UPI,
                        expectedTotal,
                        defaultCurrency,
                        null
                )));

        String resultingStatus;
        switch (eventType) {
            case "payment.succeeded" -> {
                if (order.getPaymentStatus() != PaymentStatus.SUCCEEDED) {
                    payment.markSucceeded(now);
                    paymentRepository.save(payment);
                    order.setPaymentStatus(PaymentStatus.SUCCEEDED);
                    if (order.getStatus() == OrderStatus.CANCELLED) {
                        order.markRefundRequired();
                    }
                    // Keep order.status unchanged (PLACED for acceptance, or CANCELLED if cancelled pre-webhook)
                    orderRepository.save(order);
                }
                resultingStatus = "SUCCEEDED";
            }
            case "payment.failed" -> {
                String reason = data.path("reason").asText("Payment was declined by the provider.");
                // Never downgrade an already SUCCEEDED order via a late failure webhook
                if (order.getPaymentStatus() != PaymentStatus.SUCCEEDED) {
                    payment.markFailed(reason);
                    paymentRepository.save(payment);
                    order.setPaymentStatus(PaymentStatus.FAILED);
                    orderRepository.save(order);
                    resultingStatus = "FAILED";
                } else {
                    resultingStatus = "IGNORED_ALREADY_SUCCEEDED";
                }
            }
            default -> {
                log.info("Recorded unhandled payment webhook eventType={} eventId={}", eventType, eventId);
                resultingStatus = "UNHANDLED_EVENT_TYPE";
            }
        }

        log.info("Processed payment webhook eventId={} type={} orderId={} result={}",
                eventId, eventType, orderId, resultingStatus);
        return new WebhookProcessResult(false, eventId, eventType, orderId, resultingStatus);
    }

    /**
     * Local dev simulation helper: signs a mock event with HMAC-SHA256 and routes it
     * strictly through the real processSignedWebhook verification pipeline.
     */
    @Transactional
    public WebhookProcessResult simulateMockWebhook(UUID customerId, UUID orderId, boolean succeed) {
        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        String eventId = "evt_mock_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String eventType = succeed ? "payment.succeeded" : "payment.failed";
        String amountStr = order.getTotal().setScale(2, RoundingMode.HALF_UP).toPlainString();

        String rawBody = succeed
                ? "{\"id\":\"" + eventId + "\",\"type\":\"" + eventType + "\",\"data\":{\"order_id\":\""
                        + order.getId() + "\",\"amount\":" + amountStr + "}}"
                : "{\"id\":\"" + eventId + "\",\"type\":\"" + eventType + "\",\"data\":{\"order_id\":\""
                        + order.getId() + "\",\"amount\":" + amountStr
                        + ",\"reason\":\"Simulated decline in mock gateway\"}}";

        String header = signatureVerifier.signForLocalSimulation(rawBody, Instant.now().getEpochSecond());
        return processSignedWebhook(header, rawBody);
    }
}
