-- ==============================================================================
-- Tomato Live - Phase 5: Payment Integration & Signed Webhook Idempotency
-- Creates payments and payment_webhook_events tables and updates orders check.
-- ==============================================================================

ALTER TABLE orders DROP CONSTRAINT IF EXISTS chk_orders_payment_status;
ALTER TABLE orders ADD CONSTRAINT chk_orders_payment_status CHECK (
    payment_status IN ('PENDING', 'SUCCEEDED', 'AUTHORIZED', 'PAID', 'FAILED', 'REFUNDED')
);

CREATE TABLE IF NOT EXISTS payments (
    id                   UUID           PRIMARY KEY,
    order_id             UUID           NOT NULL,
    customer_id          UUID           NOT NULL,
    provider             VARCHAR(40)    NOT NULL DEFAULT 'MOCK',
    provider_payment_id  VARCHAR(120)   NOT NULL,
    payment_method       VARCHAR(30)    NOT NULL DEFAULT 'UPI',
    amount               NUMERIC(10, 2) NOT NULL,
    currency             VARCHAR(3)     NOT NULL DEFAULT 'INR',
    status               VARCHAR(30)    NOT NULL DEFAULT 'PENDING',
    failure_reason       VARCHAR(400),
    idempotency_key      VARCHAR(128),
    paid_at              TIMESTAMPTZ,
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_payments_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT uq_payments_provider_id UNIQUE (provider_payment_id),
    CONSTRAINT chk_payments_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUNDED')),
    CONSTRAINT chk_payments_amount CHECK (amount > 0)
);

CREATE INDEX IF NOT EXISTS idx_payments_order_created ON payments (order_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payments_customer ON payments (customer_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_order_idempotency
    ON payments (order_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE TABLE IF NOT EXISTS payment_webhook_events (
    id                 UUID           PRIMARY KEY,
    event_id           VARCHAR(150)   NOT NULL,
    event_type         VARCHAR(80)    NOT NULL,
    order_id           UUID,
    amount             NUMERIC(10, 2),
    payload_sha256     VARCHAR(64)    NOT NULL,
    processing_status  VARCHAR(30)    NOT NULL DEFAULT 'PROCESSED',
    processed_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_webhook_event_id UNIQUE (event_id)
);

CREATE INDEX IF NOT EXISTS idx_webhook_events_order ON payment_webhook_events (order_id);

UPDATE system_metadata
SET value = 'phase-5-payments', updated_at = NOW()
WHERE key = 'schema_phase';
