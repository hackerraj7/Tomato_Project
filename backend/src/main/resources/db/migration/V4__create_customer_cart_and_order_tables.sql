-- ==============================================================================
-- Tomato Live - Phase 4: Customer Addresses, Shopping Cart & Food Ordering
-- Adds customer_addresses, shopping_carts, cart_items, orders, and order_items.
-- ==============================================================================

CREATE TABLE IF NOT EXISTS customer_addresses (
    id                     UUID             PRIMARY KEY,
    customer_id            UUID             NOT NULL,
    address_label          VARCHAR(20)      NOT NULL DEFAULT 'HOME',
    recipient_name         VARCHAR(120)     NOT NULL,
    phone_number           VARCHAR(20)      NOT NULL,
    address_line           VARCHAR(255)     NOT NULL,
    landmark               VARCHAR(150),
    city                   VARCHAR(100)     NOT NULL,
    state                  VARCHAR(100)     NOT NULL,
    postal_code            VARCHAR(20)      NOT NULL,
    country                VARCHAR(80)      NOT NULL DEFAULT 'India',
    latitude               DOUBLE PRECISION,
    longitude              DOUBLE PRECISION,
    delivery_instructions  VARCHAR(400),
    is_default             BOOLEAN          NOT NULL DEFAULT FALSE,
    created_at             TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ      NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_addresses_customer FOREIGN KEY (customer_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_addresses_label CHECK (address_label IN ('HOME', 'WORK', 'OTHER')),
    CONSTRAINT chk_addresses_lat CHECK (latitude IS NULL OR (latitude >= -90 AND latitude <= 90)),
    CONSTRAINT chk_addresses_lng CHECK (longitude IS NULL OR (longitude >= -180 AND longitude <= 180))
);

CREATE INDEX IF NOT EXISTS idx_addresses_customer ON customer_addresses (customer_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_customer_default_address
    ON customer_addresses (customer_id)
    WHERE is_default = TRUE;

CREATE TABLE IF NOT EXISTS shopping_carts (
    id             UUID        PRIMARY KEY,
    customer_id    UUID        NOT NULL,
    restaurant_id  UUID        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_carts_customer FOREIGN KEY (customer_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_carts_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id),
    CONSTRAINT uq_carts_customer UNIQUE (customer_id)
);

CREATE TABLE IF NOT EXISTS cart_items (
    id            UUID        PRIMARY KEY,
    cart_id       UUID        NOT NULL,
    menu_item_id  UUID        NOT NULL,
    quantity      INTEGER     NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_cart_items_cart FOREIGN KEY (cart_id) REFERENCES shopping_carts (id) ON DELETE CASCADE,
    CONSTRAINT fk_cart_items_menu_item FOREIGN KEY (menu_item_id) REFERENCES menu_items (id),
    CONSTRAINT uq_cart_items_unique UNIQUE (cart_id, menu_item_id),
    CONSTRAINT chk_cart_items_qty CHECK (quantity > 0 AND quantity <= 99)
);

CREATE INDEX IF NOT EXISTS idx_cart_items_cart ON cart_items (cart_id);

CREATE TABLE IF NOT EXISTS orders (
    id                       UUID           PRIMARY KEY,
    order_number             VARCHAR(32)    NOT NULL,
    customer_id              UUID           NOT NULL,
    restaurant_id            UUID           NOT NULL,
    delivery_address_id      UUID           NOT NULL,
    delivery_recipient_name  VARCHAR(120)   NOT NULL,
    delivery_phone           VARCHAR(20)    NOT NULL,
    delivery_address_line    VARCHAR(500)   NOT NULL,
    delivery_instructions    VARCHAR(400),
    idempotency_key          VARCHAR(128)   NOT NULL,
    status                   VARCHAR(30)    NOT NULL DEFAULT 'PLACED',
    payment_status           VARCHAR(30)    NOT NULL DEFAULT 'PENDING',
    subtotal                 NUMERIC(10, 2) NOT NULL,
    delivery_fee             NUMERIC(10, 2) NOT NULL,
    tax_amount               NUMERIC(10, 2) NOT NULL,
    discount_amount          NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    total                    NUMERIC(10, 2) NOT NULL,
    special_instructions     VARCHAR(500),
    created_at               TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_orders_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id),
    CONSTRAINT fk_orders_address FOREIGN KEY (delivery_address_id) REFERENCES customer_addresses (id),
    CONSTRAINT uq_orders_number UNIQUE (order_number),
    CONSTRAINT uq_orders_customer_idempotency UNIQUE (customer_id, idempotency_key),
    CONSTRAINT chk_orders_status CHECK (
        status IN ('PLACED', 'ACCEPTED', 'REJECTED', 'PREPARING', 'READY', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED')
    ),
    CONSTRAINT chk_orders_payment_status CHECK (
        payment_status IN ('PENDING', 'AUTHORIZED', 'PAID', 'FAILED', 'REFUNDED')
    ),
    CONSTRAINT chk_orders_amounts CHECK (
        subtotal >= 0 AND delivery_fee >= 0 AND tax_amount >= 0 AND discount_amount >= 0 AND total >= 0
    )
);

CREATE INDEX IF NOT EXISTS idx_orders_customer_created ON orders (customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_orders_restaurant_status ON orders (restaurant_id, status);

CREATE TABLE IF NOT EXISTS order_items (
    id              UUID           PRIMARY KEY,
    order_id        UUID           NOT NULL,
    menu_item_id    UUID           NOT NULL,
    item_name       VARCHAR(150)   NOT NULL,
    item_image_url  VARCHAR(500),
    unit_price      NUMERIC(10, 2) NOT NULL,
    quantity        INTEGER        NOT NULL,
    subtotal        NUMERIC(10, 2) NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_order_items_menu_item FOREIGN KEY (menu_item_id) REFERENCES menu_items (id),
    CONSTRAINT chk_order_items_qty CHECK (quantity > 0),
    CONSTRAINT chk_order_items_price CHECK (unit_price >= 0 AND subtotal >= 0)
);

CREATE INDEX IF NOT EXISTS idx_order_items_order ON order_items (order_id);

UPDATE system_metadata
SET value = 'phase-4-ordering', updated_at = NOW()
WHERE key = 'schema_phase';
