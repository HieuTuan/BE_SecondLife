-- V128: Admin-configurable Buyer Anti-Spam Policy, Buyer Trust Profiles, Abuse Audit Events & Full Lazy Locking Indexes

CREATE TABLE IF NOT EXISTS buyer_anti_spam_policies (
    id                                  UUID PRIMARY KEY,
    policy_key                          VARCHAR(40) NOT NULL UNIQUE,
    max_pending_bank_transfer_orders    INTEGER NOT NULL DEFAULT 2,
    max_unpaid_inspection_requests      INTEGER NOT NULL DEFAULT 3,
    max_unpaid_accepted_negotiations    INTEGER NOT NULL DEFAULT 3,
    rate_limit_max_actions              INTEGER NOT NULL DEFAULT 10,
    rate_limit_window_minutes           INTEGER NOT NULL DEFAULT 10,
    cooldown_violation_threshold        INTEGER NOT NULL DEFAULT 3,
    cooldown_window_hours               INTEGER NOT NULL DEFAULT 24,
    cooldown_duration_hours             INTEGER NOT NULL DEFAULT 24,
    updated_by                          UUID REFERENCES users(id),
    updated_at                          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO buyer_anti_spam_policies (
    id,
    policy_key,
    max_pending_bank_transfer_orders,
    max_unpaid_inspection_requests,
    max_unpaid_accepted_negotiations,
    rate_limit_max_actions,
    rate_limit_window_minutes,
    cooldown_violation_threshold,
    cooldown_window_hours,
    cooldown_duration_hours,
    updated_at
)
VALUES (
    '11111111-1111-4111-8111-111111111126',
    'DEFAULT',
    2,
    3,
    3,
    10,
    10,
    3,
    24,
    24,
    NOW()
)
ON CONFLICT (policy_key) DO NOTHING;

CREATE TABLE IF NOT EXISTS buyer_trust_profiles (
    id                          UUID PRIMARY KEY,
    user_id                     UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    trust_score                 INTEGER NOT NULL DEFAULT 100,
    risk_level                  VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    fraud_flagged               BOOLEAN NOT NULL DEFAULT FALSE,
    consecutive_violations      INTEGER NOT NULL DEFAULT 0,
    total_payment_expirations   INTEGER NOT NULL DEFAULT 0,
    total_completed_orders      INTEGER NOT NULL DEFAULT 0,
    cooldown_until              TIMESTAMPTZ,
    cooldown_reason             TEXT,
    last_violation_at           TIMESTAMPTZ,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_buyer_trust_profiles_risk_level
    ON buyer_trust_profiles (risk_level);

CREATE INDEX IF NOT EXISTS idx_buyer_trust_profiles_cooldown_until
    ON buyer_trust_profiles (cooldown_until);

CREATE INDEX IF NOT EXISTS idx_buyer_trust_profiles_fraud_flagged
    ON buyer_trust_profiles (fraud_flagged);

CREATE TABLE IF NOT EXISTS buyer_abuse_events (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_type      VARCHAR(50) NOT NULL,
    reference_type  VARCHAR(40),
    reference_id    UUID,
    score_delta     INTEGER NOT NULL DEFAULT 0,
    note            TEXT,
    actor_id        UUID REFERENCES users(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_buyer_abuse_events_user_created
    ON buyer_abuse_events (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_buyer_abuse_events_user_type_created
    ON buyer_abuse_events (user_id, event_type, created_at DESC);

-- Full Lazy Locking: allow multiple unpaid inspection requests (including WAITING_FEE_PAYMENT)
-- while the post stays ACTIVE; enforce one-active-per-post only once funded in Escrow.
DROP INDEX IF EXISTS uq_inspection_orders_one_active_per_post;

CREATE UNIQUE INDEX IF NOT EXISTS uq_inspection_orders_one_active_per_post
    ON inspection_orders (post_id)
    WHERE status NOT IN (
        'CANCELLED',
        'FAILED',
        'PAYMENT_EXPIRED',
        'COMPLETED',
        'WAITING_SELLER_APPROVAL',
        'WAITING_BUYER_APPROVAL',
        'WAITING_FEE_PAYMENT'
    );

-- Still prevent the same buyer from opening multiple simultaneous unpaid inspection requests on the same post.
DROP INDEX IF EXISTS uq_inspection_orders_one_pending_proposal_per_buyer_post;

CREATE UNIQUE INDEX IF NOT EXISTS uq_inspection_orders_one_pending_proposal_per_buyer_post
    ON inspection_orders (post_id, buyer_id)
    WHERE buyer_id IS NOT NULL
      AND status IN ('WAITING_SELLER_APPROVAL', 'WAITING_BUYER_APPROVAL', 'WAITING_FEE_PAYMENT');
