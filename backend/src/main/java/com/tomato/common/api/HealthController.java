package com.tomato.common.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/health")
@Tag(name = "Health", description = "Service liveness and infrastructure connectivity endpoints")
public class HealthController {

    private static final String SERVICE_NAME = "tomato-live-backend";

    private final ObjectProvider<JdbcTemplate> jdbcTemplateProvider;
    private final ObjectProvider<RedisConnectionFactory> redisConnectionFactoryProvider;

    public HealthController(
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            ObjectProvider<RedisConnectionFactory> redisConnectionFactoryProvider
    ) {
        this.jdbcTemplateProvider = jdbcTemplateProvider;
        this.redisConnectionFactoryProvider = redisConnectionFactoryProvider;
    }

    @GetMapping
    @Operation(
            summary = "Service health check",
            description = "Returns HTTP 200 when the Tomato Live backend API is running and able to serve requests."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "Service is healthy",
                    content = @Content(schema = @Schema(implementation = HealthResponse.class))
            )
    })
    public ResponseEntity<HealthResponse> health() {
        return ResponseEntity.ok(new HealthResponse("UP", SERVICE_NAME));
    }

    @GetMapping("/dependencies")
    @Operation(
            summary = "Infrastructure dependency check",
            description = "Reports live connectivity status for PostgreSQL, PostGIS, and Redis without exposing credentials."
    )
    public ResponseEntity<ApiResponse<Map<String, Object>>> dependencies() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("service", SERVICE_NAME);
        details.put("checkedAt", Instant.now());
        details.put("postgresql", checkPostgres());
        details.put("redis", checkRedis());
        return ResponseEntity.ok(ApiResponse.ok(details));
    }

    private Map<String, Object> checkPostgres() {
        Map<String, Object> result = new LinkedHashMap<>();
        JdbcTemplate jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
        if (jdbcTemplate == null) {
            result.put("status", "UNKNOWN");
            result.put("reason", "DataSource bean not configured");
            return result;
        }
        try {
            Integer ping = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            result.put("status", Integer.valueOf(1).equals(ping) ? "UP" : "DOWN");

            Boolean postgisInstalled = jdbcTemplate.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'postgis')",
                    Boolean.class
            );
            result.put("postgis", Boolean.TRUE.equals(postgisInstalled) ? "AVAILABLE" : "NOT_INSTALLED");
        } catch (Exception ex) {
            result.put("status", "DOWN");
            result.put("reason", ex.getClass().getSimpleName());
        }
        return result;
    }

    private Map<String, Object> checkRedis() {
        Map<String, Object> result = new LinkedHashMap<>();
        RedisConnectionFactory factory = redisConnectionFactoryProvider.getIfAvailable();
        if (factory == null) {
            result.put("status", "UNKNOWN");
            result.put("reason", "RedisConnectionFactory bean not configured");
            return result;
        }
        try (RedisConnection connection = factory.getConnection()) {
            String pong = connection.ping();
            result.put("status", "PONG".equalsIgnoreCase(pong) ? "UP" : "DOWN");
        } catch (Exception ex) {
            result.put("status", "DOWN");
            result.put("reason", ex.getClass().getSimpleName());
        }
        return result;
    }
}
