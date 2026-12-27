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
@Table(name = "rider_offers")
public class RiderOffer {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "dispatch_job_id", nullable = false, updatable = false)
    private UUID dispatchJobId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "rider_id", nullable = false, updatable = false)
    private UUID riderId;

    @Column(name = "distance_meters", nullable = false)
    private double distanceMeters;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OfferStatus status = OfferStatus.PENDING;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    protected RiderOffer() {
    }

    public RiderOffer(UUID dispatchJobId, UUID orderId, UUID riderId, double distanceMeters, Instant createdAt, Instant expiresAt) {
        this.id = UUID.randomUUID();
        this.dispatchJobId = dispatchJobId;
        this.orderId = orderId;
        this.riderId = riderId;
        this.distanceMeters = distanceMeters;
        this.status = OfferStatus.PENDING;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.createdAt == null) this.createdAt = Instant.now();
    }

    public boolean isExpiredAt(Instant now) {
        return !expiresAt.isAfter(now);
    }

    public void markAccepted(Instant now) {
        this.status = OfferStatus.ACCEPTED;
        this.respondedAt = now;
    }

    public void markDeclined(Instant now) {
        this.status = OfferStatus.DECLINED;
        this.respondedAt = now;
    }

    public void markExpired(Instant now) {
        this.status = OfferStatus.EXPIRED;
        this.respondedAt = now;
    }

    public void markCancelled(Instant now) {
        this.status = OfferStatus.CANCELLED;
        this.respondedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getDispatchJobId() { return dispatchJobId; }
    public UUID getOrderId() { return orderId; }
    public UUID getRiderId() { return riderId; }
    public double getDistanceMeters() { return distanceMeters; }
    public OfferStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRespondedAt() { return respondedAt; }
}
