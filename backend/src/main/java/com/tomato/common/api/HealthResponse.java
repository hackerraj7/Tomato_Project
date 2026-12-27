package com.tomato.common.api;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Service health check response")
public record HealthResponse(
        @Schema(description = "Current operational status", example = "UP")
        String status,

        @Schema(description = "Service identifier", example = "tomato-live-backend")
        String service
) {
}
