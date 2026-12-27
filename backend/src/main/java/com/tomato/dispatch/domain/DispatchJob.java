package com.tomato.dispatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dispatch_jobs")
public class DispatchJob {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_id", nullable = false, unique = true, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DispatchJobStatus status = DispatchJobStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;

    @Column(name = "search_radius_meters", nullable = false)
    private double searchRadiusMeters = 3000;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DispatchJob() {
    }

    public DispatchJob(UUID orderId, double initialRadiusMeters) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.status = DispatchJobStatus.PENDING;
        this.attemptCount = 0;
        this.searchRadiusMeters = initialRadiusMeters;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.id == null) this.id = UUID.randomUUID();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void markSearching(double radiusMeters) {
        this.status = DispatchJobStatus.SEARCHING;
        this.searchRadiusMeters = radiusMeters;
        this.attemptCount += 1;
    }

    public void markOffered(double radiusMeters) {
        this.status = DispatchJobStatus.OFFERED;
        this.searchRadiusMeters = radiusMeters;
        this.lastError = null;
    }

    public void markAssigned() {
        this.status = DispatchJobStatus.ASSIGNED;
        this.lastError = null;
    }

    public void markExhausted(String reason) {
        this.status = DispatchJobStatus.EXHAUSTED;
        this.lastError = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
    }

    public void markCancelled(String reason) {
        this.status = DispatchJobStatus.CANCELLED;
        this.lastError = reason;
    }

    public void resetForRetry() {
        this.status = DispatchJobStatus.PENDING;
        this.attemptCount = 0;
        this.lastError = null;
    }

    public UUID getId() { return id; }
    public UUID getOrderId() { return orderId; }
    public DispatchJobStatus getStatus() { return status; }
    public int getAttemptCount() { return attemptCount; }
    public double getSearchRadiusMeters() { return searchRadiusMeters; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
