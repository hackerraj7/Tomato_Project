package com.tomato.support.domain;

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
@Table(name = "support_messages")
public class SupportMessage {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "conversation_id", nullable = false, updatable = false)
    private UUID conversationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private SupportMessageRole role;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "intent", length = 50)
    private SupportIntent intent;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "requires_human_support", nullable = false)
    private boolean requiresHumanSupport = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SupportMessage() {
    }

    public SupportMessage(
            UUID conversationId,
            SupportMessageRole role,
            String content,
            SupportIntent intent,
            UUID orderId,
            boolean requiresHumanSupport
    ) {
        this.id = UUID.randomUUID();
        this.conversationId = conversationId;
        this.role = role;
        this.content = content;
        this.intent = intent;
        this.orderId = orderId;
        this.requiresHumanSupport = requiresHumanSupport;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.createdAt == null) this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getConversationId() { return conversationId; }
    public SupportMessageRole getRole() { return role; }
    public String getContent() { return content; }
    public SupportIntent getIntent() { return intent; }
    public UUID getOrderId() { return orderId; }
    public boolean isRequiresHumanSupport() { return requiresHumanSupport; }
    public Instant getCreatedAt() { return createdAt; }
}
