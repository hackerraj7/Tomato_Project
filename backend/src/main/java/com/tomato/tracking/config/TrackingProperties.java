package com.tomato.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.tracking")
public record TrackingProperties(
        double averageSpeedKmh,
        double roadFactor,
        int defaultPrepBufferMinutes,
        double minEtaRecalcMoveMeters,
        long locationFreshnessSeconds,
        long heartbeatIntervalMs,
        long sseTimeoutMs,
        int maxEmittersPerOrder
) {
    public TrackingProperties {
        if (averageSpeedKmh <= 0) averageSpeedKmh = 24.0;
        if (roadFactor < 1.0) roadFactor = 1.35;
        if (defaultPrepBufferMinutes < 0) defaultPrepBufferMinutes = 15;
        if (minEtaRecalcMoveMeters <= 0) minEtaRecalcMoveMeters = 100.0;
        if (locationFreshnessSeconds <= 0) locationFreshnessSeconds = 60;
        if (heartbeatIntervalMs <= 0) heartbeatIntervalMs = 15000;
        if (sseTimeoutMs <= 0) sseTimeoutMs = 1_800_000L;
        if (maxEmittersPerOrder <= 0) maxEmittersPerOrder = 20;
    }
}
