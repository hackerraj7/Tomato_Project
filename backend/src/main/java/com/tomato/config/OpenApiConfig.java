package com.tomato.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Value("${server.port:8080}")
    private int serverPort;

    @Bean
    public OpenAPI tomatoLiveOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Tomato Live API")
                        .description("Food delivery, intelligent rider dispatch, and live tracking platform API. Phase 2 adds JWT authentication, refresh-token rotation, password reset, and role-based authorization.")
                        .version("0.2.0")
                        .contact(new Contact()
                                .name("Tomato Live Engineering")
                                .url("https://github.com/tomato-live")))
                .servers(List.of(
                        new Server()
                                .url("http://localhost:" + serverPort)
                                .description("Local Development Server")
                ))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Short-lived JWT access token issued by /api/auth/login or /api/auth/refresh")));
    }
}
