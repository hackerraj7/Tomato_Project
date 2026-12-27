-- ==============================================================================
-- Tomato Live - Phase 8: Asynchronous Dispatch Engine & Rider Assignment
-- Adds dispatch_outbox, dispatch_jobs, rider_offers, rider_assignments, and
-- dispatch_attempts with partial unique indexes preventing double offers/assigns.
-- ==============================================================================

CREATE TABLE IF NOT EXISTS dispatch_outbox (
    id            UUID         PRIMARY KEY,
    event_type    VARCHAR(50)  NOT NULL,
    order_id      UUID         NOT NULL,
    payload_json  TEXT         NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    retry_count   INTEGER      NOT NULL DEFAULT 0,
    last_error    VARCHAR(500),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    published_at  TIMESTAMPTZ,

    CONSTRAINT chk_dispatch_outbox_status CHECK (
        status IN ('PENDING', 'PUBLISHED', 'FAILED', 'DEAD_LETTER')
    )
);

CREATE INDEX IF NOT EXISTS idx_dispatch_outbox_status_created
    ON dispatch_outbox (status, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_dispatch_outbox_order
    ON dispatch_outbox (order_id);

CREATE TABLE IF NOT EXISTS dispatch_jobs (
    id                    UUID             PRIMARY KEY,
    order_id              UUID             NOT NULL,
    status                VARCHAR(20)      NOT NULL DEFAULT 'PENDING',
    attempt_count         INTEGER          NOT NULL DEFAULT 0,
    search_radius_meters  DOUBLE PRECISION NOT NULL DEFAULT 3000,
    last_error            VARCHAR(500),
    created_at            TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ      NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_dispatch_jobs_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT uq_dispatch_jobs_order UNIQUE (order_id),
    CONSTRAINT chk_dispatch_jobs_status CHECK (
        status IN ('PENDING', 'SEARCHING', 'OFFERED', 'ASSIGNED', 'EXHAUSTED', 'CANCELLED')
    )
);

CREATE INDEX IF NOT EXISTS idx_dispatch_jobs_status ON dispatch_jobs (status, updated_at DESC);

CREATE TABLE IF NOT EXISTS rider_offers (
    id               UUID             PRIMARY KEY,
    dispatch_job_id  UUID             NOT NULL,
    order_id         UUID             NOT NULL,
    rider_id         UUID             NOT NULL,
    distance_meters  DOUBLE PRECISION NOT NULL,
    status           VARCHAR(20)      NOT NULL DEFAULT 'PENDING',
    created_at       TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    expires_at       TIMESTAMPTZ      NOT NULL,
    responded_at     TIMESTAMPTZ,

    CONSTRAINT fk_rider_offers_job FOREIGN KEY (dispatch_job_id) REFERENCES dispatch_jobs (id) ON DELETE CASCADE,
    CONSTRAINT fk_rider_offers_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_rider_offers_rider FOREIGN KEY (rider_id) REFERENCES riders (id) ON DELETE CASCADE,
    CONSTRAINT chk_rider_offers_status CHECK (
        status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'CANCELLED')
    )
);

-- At most ONE active PENDING offer per order by default
CREATE UNIQUE INDEX IF NOT EXISTS uq_rider_offers_active_order
    ON rider_offers (order_id)
    WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS idx_rider_offers_rider_status
    ON rider_offers (rider_id, status, expires_at);
CREATE INDEX IF NOT EXISTS idx_rider_offers_pending_expiry
    ON rider_offers (status, expires_at);

CREATE TABLE IF NOT EXISTS rider_assignments (
    id            UUID         PRIMARY KEY,
    order_id      UUID         NOT NULL,
    rider_id      UUID         NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    assigned_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    completed_at  TIMESTAMPTZ,
    cancelled_at  TIMESTAMPTZ,

    CONSTRAINT fk_rider_assignments_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_rider_assignments_rider FOREIGN KEY (rider_id) REFERENCES riders (id) ON DELETE CASCADE,
    CONSTRAINT chk_rider_assignments_status CHECK (
        status IN ('ACTIVE', 'COMPLETED', 'CANCELLED')
    )
);

-- PostgreSQL hard guarantee: an order can NEVER have two ACTIVE rider assignments
CREATE UNIQUE INDEX IF NOT EXISTS uq_rider_assignments_active_order
    ON rider_assignments (order_id)
    WHERE status = 'ACTIVE';
CREATE INDEX IF NOT EXISTS idx_rider_assignments_rider_status
    ON rider_assignments (rider_id, status);

CREATE TABLE IF NOT EXISTS dispatch_attempts (
    id               UUID             PRIMARY KEY,
    dispatch_job_id  UUID             NOT NULL,
    order_id         UUID             NOT NULL,
    rider_id         UUID,
    distance_meters  DOUBLE PRECISION,
    outcome          VARCHAR(30)      NOT NULL,
    reason           VARCHAR(400),
    created_at       TIMESTAMPTZ      NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_dispatch_attempts_job FOREIGN KEY (dispatch_job_id) REFERENCES dispatch_jobs (id) ON DELETE CASCADE,
    CONSTRAINT fk_dispatch_attempts_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_dispatch_attempts_rider FOREIGN KEY (rider_id) REFERENCES riders (id) ON DELETE SET NULL,
    CONSTRAINT chk_dispatch_attempts_outcome CHECK (
        outcome IN ('OFFERED', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'SKIPPED', 'NO_RIDER_FOUND', 'CANCELLED')
    )
);

CREATE INDEX IF NOT EXISTS idx_dispatch_attempts_job_created
    ON dispatch_attempts (dispatch_job_id, created_at ASC);

UPDATE system_metadata
SET value = 'phase-8-dispatch', updated_at = NOW()
WHERE key = 'schema_phase';
