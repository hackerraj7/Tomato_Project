-- ==============================================================================
-- Tomato Live - Initial PostgreSQL / PostGIS Bootstrap Script
-- Runs automatically on first container initialization in Docker Compose.
-- ==============================================================================

CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
