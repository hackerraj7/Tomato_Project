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
@Table(name = "rider_assignments")
public class RiderAssignment {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "rider_id", nullable = false, updatable = false)
    private UUID riderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AssignmentStatus status = AssignmentStatus.ACTIVE;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected RiderAssignment() {
    }

    public RiderAssignment(UUID orderId, UUID riderId, Instant assignedAt) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.riderId = riderId;
        this.status = AssignmentStatus.ACTIVE;
        this.assignedAt = assignedAt;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.assignedAt == null) this.assignedAt = Instant.now();
    }

    public void markCompleted(Instant now) {
        this.status = AssignmentStatus.COMPLETED;
        this.completedAt = now;
    }

    public void markCancelled(Instant now) {
        this.status = AssignmentStatus.CANCELLED;
        this.cancelledAt = now;
    }

    public UUID getId() { return id; }
    public UUID getOrderId() { return orderId; }
    public UUID getRiderId() { return riderId; }
    public AssignmentStatus getStatus() { return status; }
    public Instant getAssignedAt() { return assignedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
}
