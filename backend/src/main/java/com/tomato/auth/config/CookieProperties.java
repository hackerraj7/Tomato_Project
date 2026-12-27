package com.tomato.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.cookie")
public record CookieProperties(
        boolean secure,
        String sameSite,
        String refreshTokenName,
        String path
) {
    public CookieProperties {
        if (sameSite == null || sameSite.isBlank()) {
            sameSite = "Lax";
        }
        if (refreshTokenName == null || refreshTokenName.isBlank()) {
            refreshTokenName = "tomato_refresh_token";
        }
        if (path == null || path.isBlank()) {
            path = "/api/auth";
        }
    }
}
