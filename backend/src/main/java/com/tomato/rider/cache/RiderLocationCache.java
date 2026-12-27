package com.tomato.rider.cache;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Fast latest-location cache abstraction (Redis GEO + Hash in production/dev,
 * no-op in isolated test profile). PostgreSQL remains the durable source of truth.
 */
public interface RiderLocationCache {

    record CachedLocation(
            UUID riderId,
            double latitude,
            double longitude,
            Double accuracyMeters,
            Double speedMps,
            Double headingDeg,
            Instant recordedAt,
            Instant receivedAt
    ) {
    }

    void saveLatestLocation(CachedLocation location, boolean addToActiveGeo);

    Optional<CachedLocation> getLatestLocation(UUID riderId);

    void removeFromActiveGeo(UUID riderId);
}
