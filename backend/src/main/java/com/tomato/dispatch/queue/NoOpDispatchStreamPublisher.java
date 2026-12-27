package com.tomato.dispatch.queue;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
@Profile("test")
public class NoOpDispatchStreamPublisher implements DispatchStreamPublisher {

    public record PublishedEvent(UUID outboxId, UUID orderId, String payloadJson) {}

    private final List<PublishedEvent> events = new CopyOnWriteArrayList<>();

    @Override
    public void publishReadyOrder(UUID outboxId, UUID orderId, String payloadJson) {
        events.add(new PublishedEvent(outboxId, orderId, payloadJson));
    }

    public List<PublishedEvent> getPublishedEvents() {
        return List.copyOf(events);
    }

    public void clear() {
        events.clear();
    }
}
