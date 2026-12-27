package com.tomato.dispatch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.dispatch")
public record DispatchProperties(
        double initialRadiusMeters,
        double radiusStepMeters,
        double maxRadiusMeters,
        long offerTimeoutSeconds,
        int maxAttempts,
        long locationMaxAgeSeconds,
        int maxOutboxRetries,
        boolean requireVerifiedRider,
        boolean schedulerEnabled,
        String streamKey
) {
    public DispatchProperties {
        if (initialRadiusMeters <= 0) initialRadiusMeters = 3000;
        if (radiusStepMeters <= 0) radiusStepMeters = 2000;
        if (maxRadiusMeters < initialRadiusMeters) maxRadiusMeters = Math.max(10000, initialRadiusMeters);
        if (offerTimeoutSeconds <= 0) offerTimeoutSeconds = 30;
        if (maxAttempts <= 0) maxAttempts = 5;
        if (locationMaxAgeSeconds <= 0) locationMaxAgeSeconds = 60;
        if (maxOutboxRetries <= 0) maxOutboxRetries = 5;
        if (streamKey == null || streamKey.isBlank()) streamKey = "dispatch:orders:ready";
    }
}
