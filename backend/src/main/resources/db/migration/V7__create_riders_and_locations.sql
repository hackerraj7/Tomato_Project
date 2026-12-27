-- ==============================================================================
-- Tomato Live - Phase 7: Rider Management & GPS Location Ingestion
-- Creates riders, rider_location_history, optional PostGIS Point(4326) columns,
-- and adds assigned_rider_id to orders for future Phase 8 dispatch.
-- ==============================================================================

CREATE TABLE IF NOT EXISTS riders (
    id                          UUID             PRIMARY KEY,
    user_id                     UUID             NOT NULL,
    vehicle_type                VARCHAR(30)      NOT NULL DEFAULT 'MOTORCYCLE',
    vehicle_registration_number VARCHAR(40)      NOT NULL,
    verification_status         VARCHAR(30)      NOT NULL DEFAULT 'PENDING',
    availability_status         VARCHAR(20)      NOT NULL DEFAULT 'OFFLINE',
    current_latitude            DOUBLE PRECISION,
    current_longitude           DOUBLE PRECISION,
    current_accuracy_meters     DOUBLE PRECISION,
    current_speed_mps           DOUBLE PRECISION,
    current_heading_deg         DOUBLE PRECISION,
    current_location_at         TIMESTAMPTZ,
    last_seen_at                TIMESTAMPTZ,
    max_order_capacity          INTEGER          NOT NULL DEFAULT 2,
    active_order_count          INTEGER          NOT NULL DEFAULT 0,
    created_at                  TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ      NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_riders_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_riders_user UNIQUE (user_id),
    CONSTRAINT chk_riders_vehicle_type CHECK (
        vehicle_type IN ('BICYCLE', 'SCOOTER', 'MOTORCYCLE', 'CAR', 'EV_BIKE')
    ),
    CONSTRAINT chk_riders_verification CHECK (
        verification_status IN ('PENDING', 'VERIFIED', 'REJECTED')
    ),
    CONSTRAINT chk_riders_availability CHECK (
        availability_status IN ('OFFLINE', 'AVAILABLE', 'BUSY', 'SUSPENDED')
    ),
    CONSTRAINT chk_riders_lat CHECK (
        current_latitude IS NULL OR (current_latitude >= -90 AND current_latitude <= 90)
    ),
    CONSTRAINT chk_riders_lng CHECK (
        current_longitude IS NULL OR (current_longitude >= -180 AND current_longitude <= 180)
    ),
    CONSTRAINT chk_riders_accuracy CHECK (
        current_accuracy_meters IS NULL OR current_accuracy_meters >= 0
    ),
    CONSTRAINT chk_riders_speed CHECK (
        current_speed_mps IS NULL OR current_speed_mps >= 0
    ),
    CONSTRAINT chk_riders_heading CHECK (
        current_heading_deg IS NULL OR (current_heading_deg >= 0 AND current_heading_deg <= 360)
    ),
    CONSTRAINT chk_riders_capacity CHECK (
        max_order_capacity >= 1 AND max_order_capacity <= 10
    ),
    CONSTRAINT chk_riders_active_orders CHECK (
        active_order_count >= 0 AND active_order_count <= max_order_capacity
    )
);

CREATE INDEX IF NOT EXISTS idx_riders_availability_seen ON riders (availability_status, last_seen_at DESC);
CREATE INDEX IF NOT EXISTS idx_riders_verification ON riders (verification_status);

CREATE TABLE IF NOT EXISTS rider_location_history (
    id               UUID             PRIMARY KEY,
    rider_id         UUID             NOT NULL,
    latitude         DOUBLE PRECISION NOT NULL,
    longitude        DOUBLE PRECISION NOT NULL,
    accuracy_meters  DOUBLE PRECISION,
    speed_mps        DOUBLE PRECISION,
    heading_deg      DOUBLE PRECISION,
    recorded_at      TIMESTAMPTZ      NOT NULL,
    received_at      TIMESTAMPTZ      NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_rider_loc_history_rider FOREIGN KEY (rider_id) REFERENCES riders (id) ON DELETE CASCADE,
    CONSTRAINT chk_rider_loc_lat CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT chk_rider_loc_lng CHECK (longitude >= -180 AND longitude <= 180)
);

CREATE INDEX IF NOT EXISTS idx_rider_loc_history_rider_recorded
    ON rider_location_history (rider_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_rider_loc_history_received
    ON rider_location_history (received_at);

-- Add PostGIS geography(Point, 4326) columns and GIST spatial indexes when PostGIS is installed
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'postgis') THEN
        ALTER TABLE riders ADD COLUMN IF NOT EXISTS current_location geography(Point, 4326);
        CREATE INDEX IF NOT EXISTS idx_riders_location_gist ON riders USING GIST (current_location);

        ALTER TABLE rider_location_history ADD COLUMN IF NOT EXISTS location geography(Point, 4326);
        CREATE INDEX IF NOT EXISTS idx_rider_loc_history_gist ON rider_location_history USING GIST (location);
    ELSE
        RAISE WARNING 'PostGIS extension not active; skipping geography(Point,4326) columns on riders tables.';
    END IF;
END $$;

-- Link column on orders for assigned riders (populated by Phase 8 dispatch engine)
ALTER TABLE orders ADD COLUMN IF NOT EXISTS assigned_rider_id UUID;
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.table_constraints
        WHERE constraint_name = 'fk_orders_assigned_rider' AND table_name = 'orders'
    ) THEN
        ALTER TABLE orders ADD CONSTRAINT fk_orders_assigned_rider
            FOREIGN KEY (assigned_rider_id) REFERENCES riders (id) ON DELETE SET NULL;
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_orders_assigned_rider ON orders (assigned_rider_id);

UPDATE system_metadata
SET value = 'phase-7-rider-gps', updated_at = NOW()
WHERE key = 'schema_phase';
