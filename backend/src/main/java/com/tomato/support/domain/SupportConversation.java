package com.tomato.support.domain;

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
@Table(name = "support_conversations")
public class SupportConversation {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_intent", length = 50)
    private SupportIntent lastIntent;

    @Column(name = "requires_human_support", nullable = false)
    private boolean requiresHumanSupport = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SupportConversation() {
    }

    public SupportConversation(UUID customerId, UUID orderId, String title) {
        this.id = UUID.randomUUID();
        this.customerId = customerId;
        this.orderId = orderId;
        this.title = title != null && title.length() > 120 ? title.substring(0, 120) : (title != null ? title : "Support conversation");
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

    public void updateState(SupportIntent intent, UUID orderId, boolean requiresHuman) {
        this.lastIntent = intent;
        if (orderId != null) this.orderId = orderId;
        if (requiresHuman) this.requiresHumanSupport = true;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public UUID getOrderId() { return orderId; }
    public String getTitle() { return title; }
    public SupportIntent getLastIntent() { return lastIntent; }
    public boolean isRequiresHumanSupport() { return requiresHumanSupport; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
