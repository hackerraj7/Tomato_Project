package com.tomato.dispatch.queue;

import com.tomato.dispatch.config.DispatchProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
@Profile("!test")
public class RedisDispatchStreamPublisher implements DispatchStreamPublisher {

    private static final Logger log = LoggerFactory.getLogger(RedisDispatchStreamPublisher.class);

    private final StringRedisTemplate redis;
    private final DispatchProperties props;

    public RedisDispatchStreamPublisher(StringRedisTemplate redis, DispatchProperties props) {
        this.redis = redis;
        this.props = props;
    }

    @Override
    public void publishReadyOrder(UUID outboxId, UUID orderId, String payloadJson) {
        RecordId recordId = redis.opsForStream().add(
                props.streamKey(),
                Map.of(
                        "outboxId", outboxId.toString(),
                        "orderId", orderId.toString(),
                        "payload", payloadJson
                )
        );
        log.info("Published dispatch event to Redis Stream={} recordId={} orderId={}",
                props.streamKey(), recordId, orderId);
    }
}
