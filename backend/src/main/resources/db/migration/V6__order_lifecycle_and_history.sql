-- ==============================================================================
-- Tomato Live - Phase 6: Order Lifecycle, State Machine & Status History
-- Adds PICKED_UP state, lifecycle timestamps, optimistic locking version,
-- refund_required flag, and order_status_history audit table.
-- ==============================================================================

ALTER TABLE orders DROP CONSTRAINT IF EXISTS chk_orders_status;
ALTER TABLE orders ADD CONSTRAINT chk_orders_status CHECK (
    status IN (
        'PLACED', 'ACCEPTED', 'REJECTED', 'PREPARING',
        'READY', 'PICKED_UP', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED'
    )
);

ALTER TABLE orders ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS accepted_at TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS preparing_started_at TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS ready_at TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS picked_up_at TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS delivered_at TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS cancelled_at TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS cancellation_reason VARCHAR(400);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS cancelled_by_role VARCHAR(20);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS refund_required BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS last_status_updated_at TIMESTAMPTZ;

UPDATE orders
SET last_status_updated_at = COALESCE(updated_at, created_at, NOW())
WHERE last_status_updated_at IS NULL;

CREATE TABLE IF NOT EXISTS order_status_history (
    id                  UUID         PRIMARY KEY,
    order_id            UUID         NOT NULL,
    previous_status     VARCHAR(30),
    new_status          VARCHAR(30)  NOT NULL,
    changed_by_user_id  UUID,
    actor_role          VARCHAR(20)  NOT NULL,
    reason              VARCHAR(400),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_order_history_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_order_history_user FOREIGN KEY (changed_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_order_history_new_status CHECK (
        new_status IN (
            'PLACED', 'ACCEPTED', 'REJECTED', 'PREPARING',
            'READY', 'PICKED_UP', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED'
        )
    )
);

CREATE INDEX IF NOT EXISTS idx_order_history_order_created
    ON order_status_history (order_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_order_history_order_status
    ON order_status_history (order_id, new_status);

-- Backfill initial PLACED history entries for existing Phase 4/5 orders
INSERT INTO order_status_history (id, order_id, previous_status, new_status, changed_by_user_id, actor_role, reason, created_at)
SELECT o.id, o.id, NULL, 'PLACED', o.customer_id, 'CUSTOMER', 'Order placed', o.created_at
FROM orders o
WHERE NOT EXISTS (
    SELECT 1 FROM order_status_history h WHERE h.order_id = o.id
);

UPDATE system_metadata
SET value = 'phase-6-order-lifecycle', updated_at = NOW()
WHERE key = 'schema_phase';
