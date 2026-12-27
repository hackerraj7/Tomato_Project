package com.tomato.tracking.hub;

import com.tomato.tracking.config.TrackingProperties;
import com.tomato.tracking.dto.TrackingDtos.TrackingEventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe, order-scoped SSE fan-out hub with bounded emitters, sequence IDs,
 * heartbeats, slow-client eviction, and lightweight observability counters.
 */
@Component
public class OrderTrackingHub {

    private static final Logger log = LoggerFactory.getLogger(OrderTrackingHub.class);

    private final TrackingProperties props;
    private final Map<UUID, CopyOnWriteArrayList<SseEmitter>> subscribers = new ConcurrentHashMap<>();
    private final Map<UUID, AtomicLong> sequences = new ConcurrentHashMap<>();

    private final AtomicLong totalEventsPublished = new AtomicLong();
    private final AtomicLong totalDisconnects = new AtomicLong();
    private final AtomicLong totalSendFailures = new AtomicLong();

    public OrderTrackingHub(TrackingProperties props) {
        this.props = props;
    }

    public long nextSequence(UUID orderId) {
        return sequences.computeIfAbsent(orderId, k -> new AtomicLong(0)).incrementAndGet();
    }

    public long currentSequence(UUID orderId) {
        AtomicLong seq = sequences.get(orderId);
        return seq != null ? seq.get() : 0;
    }

    public SseEmitter register(UUID orderId) {
        CopyOnWriteArrayList<SseEmitter> list = subscribers.computeIfAbsent(orderId, k -> new CopyOnWriteArrayList<>());
        // Bounded safety guard against unbounded memory per order
        while (list.size() >= props.maxEmittersPerOrder()) {
            SseEmitter oldest = list.remove(0);
            try {
                oldest.complete();
            } catch (Exception ignored) {
            }
        }

        SseEmitter emitter = new SseEmitter(props.sseTimeoutMs());
        list.add(emitter);

        Runnable cleanup = () -> remove(orderId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());
        return emitter;
    }

    public <T> void sendToEmitter(SseEmitter emitter, TrackingEventEnvelope<T> envelope) {
        try {
            emitter.send(SseEmitter.event()
                    .id(String.valueOf(envelope.sequence()))
                    .name(envelope.event())
                    .data(envelope));
        } catch (IOException | IllegalStateException ex) {
            totalSendFailures.incrementAndGet();
            try {
                emitter.completeWithError(ex);
            } catch (Exception ignored) {
            }
        }
    }

    public <T> TrackingEventEnvelope<T> publish(UUID orderId, String eventName, T payload) {
        long seq = nextSequence(orderId);
        TrackingEventEnvelope<T> envelope = new TrackingEventEnvelope<>(
                eventName, seq, orderId, Instant.now(), payload
        );
        totalEventsPublished.incrementAndGet();

        List<SseEmitter> list = subscribers.get(orderId);
        if (list == null || list.isEmpty()) {
            return envelope;
        }

        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event()
                        .id(String.valueOf(seq))
                        .name(eventName)
                        .data(envelope));
            } catch (Exception ex) {
                totalSendFailures.incrementAndGet();
                remove(orderId, emitter);
                try {
                    emitter.complete();
                } catch (Exception ignored) {
                }
            }
        }
        return envelope;
    }

    public void completeOrderStream(UUID orderId) {
        List<SseEmitter> list = subscribers.remove(orderId);
        if (list == null) return;
        for (SseEmitter emitter : list) {
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        }
    }

    @Scheduled(fixedDelayString = "${app.tracking.heartbeat-interval-ms:15000}")
    public void sendHeartbeats() {
        Instant now = Instant.now();
        subscribers.forEach((orderId, list) -> {
            for (SseEmitter emitter : list) {
                try {
                    emitter.send(SseEmitter.event()
                            .name("heartbeat")
                            .data("{\"orderId\":\"" + orderId + "\",\"timestamp\":\"" + now + "\"}"));
                } catch (Exception ex) {
                    remove(orderId, emitter);
                    try {
                        emitter.complete();
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    private void remove(UUID orderId, SseEmitter emitter) {
        List<SseEmitter> list = subscribers.get(orderId);
        if (list != null && list.remove(emitter)) {
            totalDisconnects.incrementAndGet();
            if (list.isEmpty()) {
                subscribers.remove(orderId, list);
            }
        }
    }

    public int activeConnectionCount() {
        return subscribers.values().stream().mapToInt(List::size).sum();
    }

    public int activeConnectionCount(UUID orderId) {
        List<SseEmitter> list = subscribers.get(orderId);
        return list != null ? list.size() : 0;
    }

    public long getTotalEventsPublished() { return totalEventsPublished.get(); }
    public long getTotalDisconnects() { return totalDisconnects.get(); }
    public long getTotalSendFailures() { return totalSendFailures.get(); }
}
