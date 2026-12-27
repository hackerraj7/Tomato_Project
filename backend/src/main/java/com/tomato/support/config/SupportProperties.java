package com.tomato.support.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.support")
public record SupportProperties(
        String provider,
        String model,
        String apiKey,
        String baseUrl,
        long timeoutMs,
        int maxMessageLength,
        int rateLimitPerMinute,
        int delayThresholdMinutes
) {
    public SupportProperties {
        if (provider == null || provider.isBlank()) provider = "MOCK";
        if (model == null || model.isBlank()) model = "tomato-support-mock-v1";
        if (timeoutMs <= 0) timeoutMs = 8000;
        if (maxMessageLength <= 0) maxMessageLength = 1000;
        if (rateLimitPerMinute <= 0) rateLimitPerMinute = 20;
        if (delayThresholdMinutes <= 0) delayThresholdMinutes = 15;
    }
}
