package com.tomato.rider.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Updates PostGIS geography(Point, 4326) columns when PostGIS is installed on PostgreSQL.
 * Automatically degrades to a safe no-op on vanilla PostgreSQL or H2 test databases.
 */
@Component
public class PostGisLocationUpdater {

    private static final Logger log = LoggerFactory.getLogger(PostGisLocationUpdater.class);

    private final JdbcTemplate jdbcTemplate;
    private volatile boolean postGisEnabled = false;

    public PostGisLocationUpdater(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    void detectPostGis() {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM pg_extension WHERE extname = 'postgis'",
                    Integer.class
            );
            this.postGisEnabled = count != null && count > 0;
            if (postGisEnabled) {
                log.info("PostGIS detected: SRID 4326 spatial POINT updates enabled for riders.");
            }
        } catch (Exception ex) {
            this.postGisEnabled = false;
        }
    }

    public void updateRiderPoint(UUID riderId, double longitude, double latitude) {
        if (!postGisEnabled) return;
        try {
            jdbcTemplate.update(
                    "UPDATE riders SET current_location = ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography WHERE id = ?",
                    longitude, latitude, riderId
            );
        } catch (Exception ex) {
            log.warn("PostGIS rider point update skipped for riderId={}: {}", riderId, ex.getMessage());
        }
    }

    public void updateHistoryPoint(UUID historyId, double longitude, double latitude) {
        if (!postGisEnabled) return;
        try {
            jdbcTemplate.update(
                    "UPDATE rider_location_history SET location = ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography WHERE id = ?",
                    longitude, latitude, historyId
            );
        } catch (Exception ex) {
            log.warn("PostGIS history point update skipped for historyId={}: {}", historyId, ex.getMessage());
        }
    }
}
