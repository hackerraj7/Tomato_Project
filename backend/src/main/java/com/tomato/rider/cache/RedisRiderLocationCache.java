package com.tomato.rider.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@Profile("!test")
public class RedisRiderLocationCache implements RiderLocationCache {

    private static final Logger log = LoggerFactory.getLogger(RedisRiderLocationCache.class);
    public static final String ACTIVE_RIDERS_GEO_KEY = "riders:geo:active";
    private static final String LOCATION_HASH_PREFIX = "rider:location:";
    private static final Duration LOCATION_TTL = Duration.ofSeconds(120);

    private final StringRedisTemplate redis;

    public RedisRiderLocationCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void saveLatestLocation(CachedLocation loc, boolean addToActiveGeo) {
        String riderKey = loc.riderId().toString();
        try {
            if (addToActiveGeo) {
                // Redis GEO expects (longitude, latitude)
                redis.opsForGeo().add(ACTIVE_RIDERS_GEO_KEY, new Point(loc.longitude(), loc.latitude()), riderKey);
            } else {
                redis.opsForGeo().remove(ACTIVE_RIDERS_GEO_KEY, riderKey);
            }

            String hashKey = LOCATION_HASH_PREFIX + riderKey;
            Map<String, String> fields = new HashMap<>();
            fields.put("lat", String.valueOf(loc.latitude()));
            fields.put("lng", String.valueOf(loc.longitude()));
            if (loc.accuracyMeters() != null) fields.put("accuracy", String.valueOf(loc.accuracyMeters()));
            if (loc.speedMps() != null) fields.put("speed", String.valueOf(loc.speedMps()));
            if (loc.headingDeg() != null) fields.put("heading", String.valueOf(loc.headingDeg()));
            fields.put("recordedAt", loc.recordedAt().toString());
            fields.put("receivedAt", loc.receivedAt().toString());

            redis.opsForHash().putAll(hashKey, fields);
            redis.expire(hashKey, LOCATION_TTL);
        } catch (Exception ex) {
            log.warn("Redis location cache write failed for riderId={} (PostgreSQL updated safely): {}",
                    loc.riderId(), ex.getMessage());
        }
    }

    @Override
    public Optional<CachedLocation> getLatestLocation(UUID riderId) {
        try {
            Map<Object, Object> entries = redis.opsForHash().entries(LOCATION_HASH_PREFIX + riderId);
            if (entries.isEmpty()) return Optional.empty();

            return Optional.of(new CachedLocation(
                    riderId,
                    Double.parseDouble(String.valueOf(entries.get("lat"))),
                    Double.parseDouble(String.valueOf(entries.get("lng"))),
                    entries.get("accuracy") != null ? Double.parseDouble(String.valueOf(entries.get("accuracy"))) : null,
                    entries.get("speed") != null ? Double.parseDouble(String.valueOf(entries.get("speed"))) : null,
                    entries.get("heading") != null ? Double.parseDouble(String.valueOf(entries.get("heading"))) : null,
                    Instant.parse(String.valueOf(entries.get("recordedAt"))),
                    Instant.parse(String.valueOf(entries.get("receivedAt")))
            ));
        } catch (Exception ex) {
            log.warn("Redis location cache read failed for riderId={}: {}", riderId, ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void removeFromActiveGeo(UUID riderId) {
        try {
            redis.opsForGeo().remove(ACTIVE_RIDERS_GEO_KEY, riderId.toString());
        } catch (Exception ex) {
            log.warn("Redis GEO removal failed for riderId={}: {}", riderId, ex.getMessage());
        }
    }
}
