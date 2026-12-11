CREATE TABLE withdrawal_mobile_upload_sessions (
    id VARCHAR(36) PRIMARY KEY,
    token_hash VARCHAR(64) UNIQUE,
    withdrawal_id UUID NOT NULL REFERENCES wallet_withdrawals(id) ON DELETE CASCADE,
    actor_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    request_code VARCHAR(40) NOT NULL,
    purpose VARCHAR(24) NOT NULL,
    max_files INTEGER NOT NULL CHECK (max_files BETWEEN 1 AND 3),
    amount NUMERIC(18,2) NOT NULL,
    bank_name VARCHAR(120),
    masked_account_number VARCHAR(8) NOT NULL,
    account_holder_name VARCHAR(150),
    status VARCHAR(12) NOT NULL CHECK (status IN ('PENDING', 'UPLOADED', 'EXPIRED')),
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    retain_until TIMESTAMPTZ NOT NULL,
    uploaded_at TIMESTAMPTZ,
    evidence_url TEXT,
    evidence_urls JSONB NOT NULL DEFAULT '[]'::jsonb
);

CREATE INDEX idx_withdrawal_mobile_sessions_registration
    ON withdrawal_mobile_upload_sessions (withdrawal_id, actor_id, purpose);
CREATE INDEX idx_withdrawal_mobile_sessions_actor ON withdrawal_mobile_upload_sessions (actor_id);
CREATE INDEX idx_withdrawal_mobile_sessions_retention ON withdrawal_mobile_upload_sessions (retain_until, id);
