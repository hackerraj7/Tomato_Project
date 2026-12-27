package com.tomato.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "admin_audit_logs")
public class AdminAuditLog {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "actor_admin_id", nullable = false, updatable = false)
    private UUID actorAdminId;

    @Column(name = "action_type", nullable = false, length = 60, updatable = false)
    private String actionType;

    @Column(name = "target_entity", nullable = false, length = 40, updatable = false)
    private String targetEntity;

    @Column(name = "target_id", updatable = false)
    private UUID targetId;

    @Column(name = "reason", length = 500, updatable = false)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AdminAuditLog() {
    }

    public AdminAuditLog(UUID actorAdminId, String actionType, String targetEntity, UUID targetId, String reason) {
        this.id = UUID.randomUUID();
        this.actorAdminId = actorAdminId;
        this.actionType = actionType;
        this.targetEntity = targetEntity;
        this.targetId = targetId;
        this.reason = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.createdAt == null) this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getActorAdminId() { return actorAdminId; }
    public String getActionType() { return actionType; }
    public String getTargetEntity() { return targetEntity; }
    public UUID getTargetId() { return targetId; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
