-- V132: Chat Anti-Bypass Moderation (Configurable Policy, Violation Audit Log & Per-User Mute State)

CREATE TABLE IF NOT EXISTS chat_safety_policies (
    id                           UUID PRIMARY KEY,
    policy_key                   VARCHAR(40) NOT NULL UNIQUE,
    enabled                      BOOLEAN NOT NULL DEFAULT TRUE,
    max_strikes_before_mute      INTEGER NOT NULL DEFAULT 3,
    strike_window_minutes        INTEGER NOT NULL DEFAULT 60,
    mute_duration_minutes        INTEGER NOT NULL DEFAULT 15,
    split_message_check_enabled  BOOLEAN NOT NULL DEFAULT TRUE,
    split_message_history_count  INTEGER NOT NULL DEFAULT 4,
    split_message_window_minutes INTEGER NOT NULL DEFAULT 5,
    updated_by                   UUID REFERENCES users(id) ON DELETE SET NULL,
    updated_at                   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO chat_safety_policies (
    id,
    policy_key,
    enabled,
    max_strikes_before_mute,
    strike_window_minutes,
    mute_duration_minutes,
    split_message_check_enabled,
    split_message_history_count,
    split_message_window_minutes,
    updated_at
)
VALUES (
    '33333333-3333-4333-8333-333333333132',
    'DEFAULT',
    TRUE,
    3,
    60,
    15,
    TRUE,
    4,
    5,
    NOW()
)
ON CONFLICT (policy_key) DO NOTHING;

CREATE TABLE IF NOT EXISTS chat_safety_violations (
    id                 UUID PRIMARY KEY,
    room_id            UUID NOT NULL REFERENCES chat_rooms(room_id) ON DELETE CASCADE,
    post_id            UUID REFERENCES posts(id) ON DELETE SET NULL,
    sender_id          UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    violation_code     VARCHAR(60) NOT NULL,
    rule_label         VARCHAR(160) NOT NULL,
    original_excerpt   TEXT NOT NULL,
    normalized_excerpt TEXT,
    detected_pattern   VARCHAR(200),
    strike_number      INTEGER NOT NULL DEFAULT 1,
    muted_until        TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_chat_safety_violations_sender_created
    ON chat_safety_violations (sender_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_chat_safety_violations_code_created
    ON chat_safety_violations (violation_code, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_chat_safety_violations_room_created
    ON chat_safety_violations (room_id, created_at DESC);

CREATE TABLE IF NOT EXISTS chat_user_safety_states (
    user_id                UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    recent_violation_count INTEGER NOT NULL DEFAULT 0,
    window_started_at      TIMESTAMPTZ,
    muted_until            TIMESTAMPTZ,
    total_violations       INTEGER NOT NULL DEFAULT 0,
    last_violation_at      TIMESTAMPTZ,
    last_violation_code    VARCHAR(60),
    unmuted_by             UUID REFERENCES users(id) ON DELETE SET NULL,
    unmuted_at             TIMESTAMPTZ,
    unmute_reason          TEXT,
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_chat_user_safety_states_muted
    ON chat_user_safety_states (muted_until DESC);

CREATE INDEX IF NOT EXISTS idx_chat_messages_room_sender_sent_at
    ON chat_messages (room_id, sender_id, sent_at DESC);
