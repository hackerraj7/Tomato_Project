-- ==============================================================================
-- Tomato Live - Phase 10: AI-Powered Customer Support Conversations
-- Persists customer-owned support conversations and grounded message history.
-- ==============================================================================

CREATE TABLE IF NOT EXISTS support_conversations (
    id                      UUID          PRIMARY KEY,
    customer_id             UUID          NOT NULL,
    order_id                UUID,
    title                   VARCHAR(120)  NOT NULL DEFAULT 'Support conversation',
    last_intent             VARCHAR(50),
    requires_human_support  BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_support_conv_customer FOREIGN KEY (customer_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_support_conv_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_support_conv_customer_updated
    ON support_conversations (customer_id, updated_at DESC);

CREATE TABLE IF NOT EXISTS support_messages (
    id                      UUID         PRIMARY KEY,
    conversation_id         UUID         NOT NULL,
    role                    VARCHAR(20)  NOT NULL,
    content                 TEXT         NOT NULL,
    intent                  VARCHAR(50),
    order_id                UUID,
    requires_human_support  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_support_msg_conv FOREIGN KEY (conversation_id) REFERENCES support_conversations (id) ON DELETE CASCADE,
    CONSTRAINT chk_support_msg_role CHECK (role IN ('CUSTOMER', 'ASSISTANT', 'SYSTEM'))
);

CREATE INDEX IF NOT EXISTS idx_support_msg_conv_created
    ON support_messages (conversation_id, created_at ASC);

UPDATE system_metadata
SET value = 'phase-10-ai-support', updated_at = NOW()
WHERE key = 'schema_phase';
