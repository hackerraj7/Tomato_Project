-- ==============================================================================
-- Tomato Live - Phase 3: Restaurant Onboarding, Menu Management & Catalogue
-- Creates restaurants, operating hours, menu categories, menu items, images,
-- and admin audit log tables.
-- ==============================================================================

CREATE TABLE IF NOT EXISTS restaurants (
    id                          UUID           PRIMARY KEY,
    owner_user_id               UUID           NOT NULL,
    restaurant_name             VARCHAR(150)   NOT NULL,
    slug                        VARCHAR(180)   NOT NULL,
    description                 VARCHAR(1000),
    email                       VARCHAR(255)   NOT NULL,
    phone_number                VARCHAR(20)    NOT NULL,
    address_line                VARCHAR(255)   NOT NULL,
    city                        VARCHAR(100)   NOT NULL,
    state                       VARCHAR(100)   NOT NULL,
    postal_code                 VARCHAR(20)    NOT NULL,
    country                     VARCHAR(80)    NOT NULL DEFAULT 'India',
    latitude                    DOUBLE PRECISION,
    longitude                   DOUBLE PRECISION,
    cuisine_types               VARCHAR(500)   NOT NULL DEFAULT '',
    average_preparation_minutes INTEGER        NOT NULL DEFAULT 25,
    minimum_order_amount        NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    restaurant_image_url        VARCHAR(500),
    banner_image_url            VARCHAR(500),
    is_open                     BOOLEAN        NOT NULL DEFAULT FALSE,
    is_active                   BOOLEAN        NOT NULL DEFAULT TRUE,
    approval_status             VARCHAR(30)    NOT NULL DEFAULT 'PENDING',
    approval_notes              VARCHAR(500),
    approved_by                 UUID,
    approved_at                 TIMESTAMPTZ,
    created_at                  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_restaurants_owner FOREIGN KEY (owner_user_id) REFERENCES users (id),
    CONSTRAINT fk_restaurants_approved_by FOREIGN KEY (approved_by) REFERENCES users (id),
    CONSTRAINT uq_restaurants_owner UNIQUE (owner_user_id),
    CONSTRAINT uq_restaurants_slug UNIQUE (slug),
    CONSTRAINT chk_restaurants_approval_status CHECK (
        approval_status IN ('PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED')
    ),
    CONSTRAINT chk_restaurants_prep_time CHECK (
        average_preparation_minutes > 0 AND average_preparation_minutes <= 180
    ),
    CONSTRAINT chk_restaurants_min_order CHECK (minimum_order_amount >= 0)
);

CREATE INDEX IF NOT EXISTS idx_restaurants_city ON restaurants (city);
CREATE INDEX IF NOT EXISTS idx_restaurants_approval_active ON restaurants (approval_status, is_active);

-- Add PostGIS geography column & GIST spatial index when PostGIS is installed
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'postgis') THEN
        ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS location geography(Point, 4326);
        CREATE INDEX IF NOT EXISTS idx_restaurants_location_gist ON restaurants USING GIST (location);
    ELSE
        RAISE WARNING 'PostGIS extension not active; skipping geography(Point,4326) column on restaurants. Use Docker Compose postgis/postgis for spatial queries.';
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS restaurant_operating_hours (
    id             UUID        PRIMARY KEY,
    restaurant_id  UUID        NOT NULL,
    day_of_week    VARCHAR(15) NOT NULL,
    opening_time   TIME,
    closing_time   TIME,
    is_closed      BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_hours_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id) ON DELETE CASCADE,
    CONSTRAINT uq_hours_restaurant_day UNIQUE (restaurant_id, day_of_week),
    CONSTRAINT chk_hours_day CHECK (
        day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')
    )
);

CREATE INDEX IF NOT EXISTS idx_hours_restaurant ON restaurant_operating_hours (restaurant_id);

CREATE TABLE IF NOT EXISTS menu_categories (
    id             UUID         PRIMARY KEY,
    restaurant_id  UUID         NOT NULL,
    category_name  VARCHAR(100) NOT NULL,
    description    VARCHAR(400),
    display_order  INTEGER      NOT NULL DEFAULT 0,
    is_active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_categories_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id) ON DELETE CASCADE,
    CONSTRAINT uq_categories_restaurant_name UNIQUE (restaurant_id, category_name)
);

CREATE INDEX IF NOT EXISTS idx_categories_restaurant_order ON menu_categories (restaurant_id, display_order);

CREATE TABLE IF NOT EXISTS menu_items (
    id                        UUID           PRIMARY KEY,
    restaurant_id             UUID           NOT NULL,
    category_id               UUID           NOT NULL,
    item_name                 VARCHAR(150)   NOT NULL,
    slug                      VARCHAR(180)   NOT NULL,
    description               VARCHAR(1000),
    price                     NUMERIC(10, 2) NOT NULL,
    discounted_price          NUMERIC(10, 2),
    image_url                 VARCHAR(500),
    food_type                 VARCHAR(20)    NOT NULL,
    preparation_time_minutes  INTEGER        NOT NULL DEFAULT 15,
    is_available              BOOLEAN        NOT NULL DEFAULT TRUE,
    is_featured               BOOLEAN        NOT NULL DEFAULT FALSE,
    is_active                 BOOLEAN        NOT NULL DEFAULT TRUE,
    display_order             INTEGER        NOT NULL DEFAULT 0,
    created_at                TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_items_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id) ON DELETE CASCADE,
    CONSTRAINT fk_items_category FOREIGN KEY (category_id) REFERENCES menu_categories (id) ON DELETE RESTRICT,
    CONSTRAINT uq_items_restaurant_slug UNIQUE (restaurant_id, slug),
    CONSTRAINT chk_items_food_type CHECK (food_type IN ('VEG', 'NON_VEG', 'VEGAN', 'EGG')),
    CONSTRAINT chk_items_price CHECK (price > 0),
    CONSTRAINT chk_items_discount CHECK (discounted_price IS NULL OR (discounted_price >= 0 AND discounted_price <= price)),
    CONSTRAINT chk_items_prep_time CHECK (preparation_time_minutes > 0 AND preparation_time_minutes <= 180)
);

CREATE INDEX IF NOT EXISTS idx_items_restaurant_active ON menu_items (restaurant_id, is_active);
CREATE INDEX IF NOT EXISTS idx_items_category ON menu_items (category_id);
CREATE INDEX IF NOT EXISTS idx_items_food_type ON menu_items (food_type);

CREATE TABLE IF NOT EXISTS restaurant_images (
    id             UUID         PRIMARY KEY,
    restaurant_id  UUID         NOT NULL,
    image_url      VARCHAR(500) NOT NULL,
    image_type     VARCHAR(30)  NOT NULL,
    display_order  INTEGER      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_images_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id) ON DELETE CASCADE,
    CONSTRAINT chk_images_type CHECK (image_type IN ('LOGO', 'BANNER', 'GALLERY', 'MENU_ITEM'))
);

CREATE INDEX IF NOT EXISTS idx_images_restaurant ON restaurant_images (restaurant_id);

CREATE TABLE IF NOT EXISTS restaurant_audit_logs (
    id               UUID         PRIMARY KEY,
    restaurant_id    UUID         NOT NULL,
    actor_user_id    UUID         NOT NULL,
    action           VARCHAR(40)  NOT NULL,
    previous_status  VARCHAR(30),
    new_status       VARCHAR(30),
    reason           VARCHAR(500),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_audit_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id) ON DELETE CASCADE,
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_user_id) REFERENCES users (id)
);

CREATE INDEX IF NOT EXISTS idx_audit_restaurant ON restaurant_audit_logs (restaurant_id, created_at DESC);

UPDATE system_metadata
SET value = 'phase-3-catalogue', updated_at = NOW()
WHERE key = 'schema_phase';
