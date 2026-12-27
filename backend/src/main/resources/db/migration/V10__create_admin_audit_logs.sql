-- ==============================================================================
-- Tomato Live - Phase 11: Admin Audit Logs & Analytics Indexes
-- Adds admin_audit_logs for sensitive administrative actions and date indexes.
-- ==============================================================================

CREATE TABLE IF NOT EXISTS admin_audit_logs (
    id              UUID          PRIMARY KEY,
    actor_admin_id  UUID          NOT NULL,
    action_type     VARCHAR(60)   NOT NULL,
    target_entity   VARCHAR(40)   NOT NULL,
    target_id       UUID,
    reason          VARCHAR(500),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_admin_audit_actor FOREIGN KEY (actor_admin_id) REFERENCES users (id)
);

CREATE INDEX IF NOT EXISTS idx_admin_audit_created ON admin_audit_logs (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_target ON admin_audit_logs (target_entity, target_id);
CREATE INDEX IF NOT EXISTS idx_admin_audit_actor ON admin_audit_logs (actor_admin_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_orders_created_at ON orders (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payments_status_created ON payments (status, created_at DESC);

UPDATE system_metadata
SET value = 'phase-11-admin-analytics', updated_at = NOW()
WHERE key = 'schema_phase';
