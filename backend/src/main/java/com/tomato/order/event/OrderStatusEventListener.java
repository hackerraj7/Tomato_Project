package com.tomato.order.event;

import com.tomato.dispatch.config.DispatchProperties;
import com.tomato.dispatch.service.DispatchService;
import com.tomato.order.domain.OrderStatus;
import com.tomato.tracking.service.OrderTrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Post-commit listener decoupling order state events from HTTP request handling.
 * Wakes the async dispatch worker on READY and broadcasts real-time SSE tracking updates.
 */
@Component
public class OrderStatusEventListener {

    private static final Logger log = LoggerFactory.getLogger(OrderStatusEventListener.class);

    private final DispatchService dispatchService;
    private final DispatchProperties dispatchProperties;
    private final OrderTrackingService trackingService;

    public OrderStatusEventListener(
            DispatchService dispatchService,
            DispatchProperties dispatchProperties,
            OrderTrackingService trackingService
    ) {
        this.dispatchService = dispatchService;
        this.dispatchProperties = dispatchProperties;
        this.trackingService = trackingService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        log.info("Order lifecycle event committed: order={} {} -> {} actor={} refundRequired={}",
                event.orderNumber(),
                event.previousStatus(),
                event.newStatus(),
                event.actorRole(),
                event.refundRequired());

        // Real-time SSE tracking fan-out (isolated per orderId)
        try {
            trackingService.publishOrderStatusChanged(
                    event.orderId(),
                    event.previousStatus(),
                    event.newStatus(),
                    event.reason()
            );
        } catch (Exception ex) {
            log.warn("Tracking event broadcast failed for order={}: {}", event.orderNumber(), ex.getMessage());
        }

        if (event.newStatus() == OrderStatus.READY && dispatchProperties.schedulerEnabled()) {
            try {
                dispatchService.processPendingOutbox();
            } catch (Exception ex) {
                log.warn("Async dispatch wake failed for order={} (scheduler will retry outbox): {}",
                        event.orderNumber(), ex.getMessage());
            }
        }
    }
}
