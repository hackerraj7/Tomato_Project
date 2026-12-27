package com.tomato.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_webhook_events")
public class PaymentWebhookEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true, length = 150)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "amount", precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "payload_sha256", nullable = false, length = 64)
    private String payloadSha256;

    @Column(name = "processing_status", nullable = false, length = 30)
    private String processingStatus = "PROCESSED";

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    protected PaymentWebhookEvent() {
    }

    public PaymentWebhookEvent(
            String eventId,
            String eventType,
            UUID orderId,
            BigDecimal amount,
            String payloadSha256,
            String processingStatus
    ) {
        this.id = UUID.randomUUID();
        this.eventId = eventId;
        this.eventType = eventType;
        this.orderId = orderId;
        this.amount = amount;
        this.payloadSha256 = payloadSha256;
        this.processingStatus = processingStatus;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) this.id = UUID.randomUUID();
        this.processedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public UUID getOrderId() { return orderId; }
    public BigDecimal getAmount() { return amount; }
    public String getProcessingStatus() { return processingStatus; }
    public Instant getProcessedAt() { return processedAt; }
}
