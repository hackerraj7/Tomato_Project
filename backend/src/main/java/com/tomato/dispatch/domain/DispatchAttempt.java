package com.tomato.dispatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dispatch_attempts")
public class DispatchAttempt {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "dispatch_job_id", nullable = false, updatable = false)
    private UUID dispatchJobId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "rider_id", updatable = false)
    private UUID riderId;

    @Column(name = "distance_meters")
    private Double distanceMeters;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 30)
    private DispatchAttemptOutcome outcome;

    @Column(name = "reason", length = 400)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DispatchAttempt() {
    }

    public DispatchAttempt(
            UUID dispatchJobId,
            UUID orderId,
            UUID riderId,
            Double distanceMeters,
            DispatchAttemptOutcome outcome,
            String reason
    ) {
        this.id = UUID.randomUUID();
        this.dispatchJobId = dispatchJobId;
        this.orderId = orderId;
        this.riderId = riderId;
        this.distanceMeters = distanceMeters;
        this.outcome = outcome;
        this.reason = reason != null && reason.length() > 400 ? reason.substring(0, 400) : reason;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.createdAt == null) this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getDispatchJobId() { return dispatchJobId; }
    public UUID getOrderId() { return orderId; }
    public UUID getRiderId() { return riderId; }
    public Double getDistanceMeters() { return distanceMeters; }
    public DispatchAttemptOutcome getOutcome() { return outcome; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
