package com.tomato.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Authentication token payload")
public record AuthResponseData(
        @Schema(description = "Short-lived JWT access token")
        String accessToken,
        @Schema(description = "Authorization header scheme", example = "Bearer")
        String tokenType,
        @Schema(description = "Access token TTL in seconds", example = "900")
        long expiresIn,
        UserSummaryDto user
) {
    public static AuthResponseData bearer(String accessToken, long expiresIn, UserSummaryDto user) {
        return new AuthResponseData(accessToken, "Bearer", expiresIn, user);
    }
}
