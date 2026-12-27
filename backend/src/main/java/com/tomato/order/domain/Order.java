package com.tomato.order.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_number", nullable = false, unique = true, length = 32)
    private String orderNumber;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "restaurant_id", nullable = false, updatable = false)
    private UUID restaurantId;

    @Column(name = "assigned_rider_id")
    private UUID assignedRiderId;

    @Column(name = "delivery_address_id", nullable = false, updatable = false)
    private UUID deliveryAddressId;

    @Column(name = "delivery_recipient_name", nullable = false, length = 120)
    private String deliveryRecipientName;

    @Column(name = "delivery_phone", nullable = false, length = 20)
    private String deliveryPhone;

    @Column(name = "delivery_address_line", nullable = false, length = 500)
    private String deliveryAddressLine;

    @Column(name = "delivery_instructions", length = 400)
    private String deliveryInstructions;

    @Column(name = "idempotency_key", nullable = false, length = 128, updatable = false)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private OrderStatus status = OrderStatus.PLACED;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 30)
    private PaymentStatus paymentStatus = PaymentStatus.PENDING;

    @Column(name = "subtotal", nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "delivery_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal deliveryFee;

    @Column(name = "tax_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal taxAmount;

    @Column(name = "discount_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "total", nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Column(name = "special_instructions", length = 500)
    private String specialInstructions;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "preparing_started_at")
    private Instant preparingStartedAt;

    @Column(name = "ready_at")
    private Instant readyAt;

    @Column(name = "picked_up_at")
    private Instant pickedUpAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 400)
    private String cancellationReason;

    @Column(name = "cancelled_by_role", length = 20)
    private String cancelledByRole;

    @Column(name = "refund_required", nullable = false)
    private boolean refundRequired = false;

    @Column(name = "last_status_updated_at")
    private Instant lastStatusUpdatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Order() {
    }

    public Order(
            String orderNumber,
            UUID customerId,
            UUID restaurantId,
            UUID deliveryAddressId,
            String deliveryRecipientName,
            String deliveryPhone,
            String deliveryAddressLine,
            String deliveryInstructions,
            String idempotencyKey,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal discountAmount,
            BigDecimal total,
            String specialInstructions
    ) {
        this.id = UUID.randomUUID();
        this.orderNumber = orderNumber;
        this.customerId = customerId;
        this.restaurantId = restaurantId;
        this.deliveryAddressId = deliveryAddressId;
        this.deliveryRecipientName = deliveryRecipientName;
        this.deliveryPhone = deliveryPhone;
        this.deliveryAddressLine = deliveryAddressLine;
        this.deliveryInstructions = deliveryInstructions;
        this.idempotencyKey = idempotencyKey;
        this.status = OrderStatus.PLACED;
        this.paymentStatus = PaymentStatus.PENDING;
        this.subtotal = subtotal;
        this.deliveryFee = deliveryFee;
        this.taxAmount = taxAmount;
        this.discountAmount = discountAmount;
        this.total = total;
        this.specialInstructions = specialInstructions;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.id == null) this.id = UUID.randomUUID();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.lastStatusUpdatedAt == null) this.lastStatusUpdatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void applyTransition(OrderStatus nextStatus, String actorRole, String reason, Instant now) {
        this.status = nextStatus;
        this.lastStatusUpdatedAt = now;
        switch (nextStatus) {
            case ACCEPTED -> this.acceptedAt = now;
            case PREPARING -> this.preparingStartedAt = now;
            case READY -> this.readyAt = now;
            case PICKED_UP -> this.pickedUpAt = now;
            case DELIVERED -> this.deliveredAt = now;
            case CANCELLED -> {
                this.cancelledAt = now;
                this.cancelledByRole = actorRole;
                this.cancellationReason = reason;
                if (this.paymentStatus == PaymentStatus.SUCCEEDED
                        || this.paymentStatus == PaymentStatus.PAID) {
                    this.refundRequired = true;
                }
            }
            default -> {
            }
        }
    }

    public UUID getId() { return id; }
    public String getOrderNumber() { return orderNumber; }
    public UUID getCustomerId() { return customerId; }
    public UUID getRestaurantId() { return restaurantId; }
    public UUID getAssignedRiderId() { return assignedRiderId; }
    public void setAssignedRiderId(UUID assignedRiderId) { this.assignedRiderId = assignedRiderId; }
    public UUID getDeliveryAddressId() { return deliveryAddressId; }
    public String getDeliveryRecipientName() { return deliveryRecipientName; }
    public String getDeliveryPhone() { return deliveryPhone; }
    public String getDeliveryAddressLine() { return deliveryAddressLine; }
    public String getDeliveryInstructions() { return deliveryInstructions; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public OrderStatus getStatus() { return status; }
    public PaymentStatus getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(PaymentStatus paymentStatus) { this.paymentStatus = paymentStatus; }
    public void markRefundRequired() { this.refundRequired = true; }
    public void markRefunded() {
        this.paymentStatus = PaymentStatus.REFUNDED;
        this.refundRequired = false;
    }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDeliveryFee() { return deliveryFee; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTotal() { return total; }
    public String getSpecialInstructions() { return specialInstructions; }
    public Long getVersion() { return version; }
    public Instant getAcceptedAt() { return acceptedAt; }
    public Instant getPreparingStartedAt() { return preparingStartedAt; }
    public Instant getReadyAt() { return readyAt; }
    public Instant getPickedUpAt() { return pickedUpAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public String getCancellationReason() { return cancellationReason; }
    public String getCancelledByRole() { return cancelledByRole; }
    public boolean isRefundRequired() { return refundRequired; }
    public Instant getLastStatusUpdatedAt() { return lastStatusUpdatedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
