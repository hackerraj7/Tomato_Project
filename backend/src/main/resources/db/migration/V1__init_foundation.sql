-- ==============================================================================
-- Tomato Live - Phase 1 Foundation Migration
-- Establishes schema baseline metadata and enables PostGIS when installed.
-- Domain tables are introduced incrementally starting in Phase 2.
-- ==============================================================================

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_available_extensions WHERE name = 'postgis') THEN
        CREATE EXTENSION IF NOT EXISTS postgis;
    ELSE
        RAISE WARNING 'PostGIS extension is not installed on this PostgreSQL server. Run via Docker Compose (postgis/postgis) for geospatial support.';
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS system_metadata (
    key         VARCHAR(100) PRIMARY KEY,
    value       VARCHAR(255) NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

INSERT INTO system_metadata (key, value)
VALUES ('schema_phase', 'phase-1-foundation')
ON CONFLICT (key) DO NOTHING;
