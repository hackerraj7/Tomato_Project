package com.tomato.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        String secret,
        long accessTokenExpiration,
        long refreshTokenExpiration,
        String issuer
) {
    public JwtProperties {
        if (accessTokenExpiration <= 0) {
            accessTokenExpiration = 900;
        }
        if (refreshTokenExpiration <= 0) {
            refreshTokenExpiration = 604800;
        }
        if (issuer == null || issuer.isBlank()) {
            issuer = "tomato-live";
        }
    }
}
