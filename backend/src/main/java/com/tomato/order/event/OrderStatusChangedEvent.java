package com.tomato.order.event;

import com.tomato.order.domain.OrderStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Internal domain event emitted after an order lifecycle transition commits.
 * Prepared for Phase 9 real-time SSE / Redis Pub/Sub dispatch without coupling HTTP handlers.
 */
public record OrderStatusChangedEvent(
        UUID orderId,
        String orderNumber,
        UUID customerId,
        UUID restaurantId,
        OrderStatus previousStatus,
        OrderStatus newStatus,
        UUID changedByUserId,
        String actorRole,
        String reason,
        boolean refundRequired,
        Instant occurredAt
) {
}
