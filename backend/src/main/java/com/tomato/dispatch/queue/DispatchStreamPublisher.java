package com.tomato.dispatch.queue;

import java.util.UUID;

/**
 * Queue transport abstraction for publishing READY order dispatch events.
 * Redis Streams is used in dev/prod; isolated tests use an in-memory recorder.
 */
public interface DispatchStreamPublisher {

    void publishReadyOrder(UUID outboxId, UUID orderId, String payloadJson);
}
