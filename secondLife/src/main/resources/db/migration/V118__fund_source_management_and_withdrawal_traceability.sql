-- V118: Admin Fund Source Management, Withdrawal Fund Flow Traceability, and Manual Reconciliation

CREATE TABLE IF NOT EXISTS platform_fund_source_accounts (
    id UUID PRIMARY KEY,
    internal_code VARCHAR(40) NOT NULL UNIQUE,
    bank_code VARCHAR(30) NOT NULL,
    bank_name VARCHAR(120) NOT NULL,
    account_holder_name VARCHAR(150) NOT NULL,
    account_number VARCHAR(50) NOT NULL,
    account_type VARCHAR(30) NOT NULL,
    purpose VARCHAR(30) NOT NULL,
    allow_staff_withdrawal BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    note TEXT,
    created_by UUID REFERENCES users(id),
    updated_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_fund_source_account_type CHECK (account_type IN ('RECEIVING', 'PAYOUT', 'PAYMENT', 'OPERATING')),
    CONSTRAINT chk_fund_source_purpose CHECK (purpose IN ('INFLOW_ONLY', 'OUTFLOW_ONLY', 'BOTH', 'OPERATING_RESERVE')),
    CONSTRAINT chk_fund_source_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX IF NOT EXISTS idx_platform_fund_source_status_staff
    ON platform_fund_source_accounts (status, allow_staff_withdrawal);

CREATE TABLE IF NOT EXISTS platform_fund_source_account_audits (
    id UUID PRIMARY KEY,
    source_account_id UUID NOT NULL REFERENCES platform_fund_source_accounts(id),
    action VARCHAR(30) NOT NULL,
    old_status VARCHAR(20),
    new_status VARCHAR(20),
    change_summary TEXT NOT NULL,
    reason TEXT,
    actor_id UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_fund_source_audits_account_created
    ON platform_fund_source_account_audits (source_account_id, created_at DESC);

ALTER TABLE wallet_withdrawals
    ADD COLUMN IF NOT EXISTS source_account_id UUID REFERENCES platform_fund_source_accounts(id);

ALTER TABLE wallet_withdrawals
    ADD COLUMN IF NOT EXISTS bank_transaction_ref VARCHAR(120);

CREATE INDEX IF NOT EXISTS idx_wallet_withdrawals_source_account
    ON wallet_withdrawals (source_account_id);

CREATE TABLE IF NOT EXISTS fund_source_transactions (
    id UUID PRIMARY KEY,
    transaction_code VARCHAR(40) NOT NULL UNIQUE,
    source_account_id UUID REFERENCES platform_fund_source_accounts(id),
    source_account_code_snapshot VARCHAR(40),
    source_bank_name_snapshot VARCHAR(120),
    source_account_number_masked VARCHAR(50),
    source_account_holder_snapshot VARCHAR(150),
    direction VARCHAR(20) NOT NULL,
    transaction_type VARCHAR(40) NOT NULL,
    reference_type VARCHAR(40) NOT NULL,
    reference_id UUID,
    reference_code VARCHAR(80),
    withdrawal_id UUID REFERENCES wallet_withdrawals(id),
    wallet_transaction_id UUID REFERENCES wallet_transactions(id),
    amount NUMERIC(18, 2) NOT NULL,
    currency VARCHAR(10) NOT NULL DEFAULT 'VND',
    external_bank_reference VARCHAR(120),
    transfer_description TEXT,
    destination_bank_code VARCHAR(30),
    destination_bank_name VARCHAR(120),
    destination_account_number VARCHAR(50),
    destination_account_holder VARCHAR(150),
    related_user_id UUID REFERENCES users(id),
    related_user_name VARCHAR(150),
    related_user_role VARCHAR(30),
    accepted_by_staff_id UUID REFERENCES users(id),
    evidence_uploaded_by_staff_id UUID REFERENCES users(id),
    confirmed_by_staff_id UUID REFERENCES users(id),
    evidence_url TEXT,
    transfer_status VARCHAR(30) NOT NULL DEFAULT 'RECORDED',
    transaction_status VARCHAR(30) NOT NULL DEFAULT 'RECORDED',
    reconciliation_status VARCHAR(30) NOT NULL DEFAULT 'PENDING_RECONCILIATION',
    reconciled_by UUID REFERENCES users(id),
    reconciled_at TIMESTAMPTZ,
    reconciliation_note TEXT,
    transferred_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_fund_source_tx_direction CHECK (direction IN ('INFLOW', 'OUTFLOW')),
    CONSTRAINT chk_fund_source_tx_type CHECK (transaction_type IN ('USER_WITHDRAWAL', 'USER_DEPOSIT', 'ORDER_BANK_PAYMENT', 'OTHER_ADJUSTMENT')),
    CONSTRAINT chk_fund_source_tx_transfer_status CHECK (transfer_status IN ('RECORDED', 'FAILED', 'REVERSED')),
    CONSTRAINT chk_fund_source_tx_status CHECK (transaction_status IN ('RECORDED', 'CANCELLED', 'ADJUSTED')),
    CONSTRAINT chk_fund_source_tx_reconciliation_status CHECK (reconciliation_status IN ('NOT_RECORDED', 'PENDING_RECONCILIATION', 'RECONCILED', 'MISMATCH', 'UNDER_REVIEW', 'REVERSED'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_fund_source_tx_active_withdrawal
    ON fund_source_transactions (withdrawal_id)
    WHERE withdrawal_id IS NOT NULL AND transaction_status <> 'CANCELLED';

CREATE UNIQUE INDEX IF NOT EXISTS uq_fund_source_tx_source_bank_ref
    ON fund_source_transactions (source_account_id, external_bank_reference)
    WHERE source_account_id IS NOT NULL
      AND external_bank_reference IS NOT NULL
      AND external_bank_reference <> ''
      AND transaction_status <> 'CANCELLED';

CREATE INDEX IF NOT EXISTS idx_fund_source_tx_source_account
    ON fund_source_transactions (source_account_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_fund_source_tx_reconciliation
    ON fund_source_transactions (reconciliation_status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_fund_source_tx_direction_created
    ON fund_source_transactions (direction, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_fund_source_tx_confirmed_staff
    ON fund_source_transactions (confirmed_by_staff_id);

CREATE TABLE IF NOT EXISTS fund_source_transaction_history (
    id UUID PRIMARY KEY,
    fund_transaction_id UUID NOT NULL REFERENCES fund_source_transactions(id),
    old_reconciliation_status VARCHAR(30),
    new_reconciliation_status VARCHAR(30),
    action VARCHAR(40) NOT NULL,
    reason TEXT,
    actor_id UUID REFERENCES users(id),
    actor_role VARCHAR(30),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_fund_source_tx_history_tx_created
    ON fund_source_transaction_history (fund_transaction_id, created_at ASC);

-- Honest, idempotent backfill for historical transferred withdrawals.
-- Never fabricate a source_account_id for legacy records.
INSERT INTO fund_source_transactions (
    id,
    transaction_code,
    source_account_id,
    source_account_code_snapshot,
    source_bank_name_snapshot,
    source_account_number_masked,
    source_account_holder_snapshot,
    direction,
    transaction_type,
    reference_type,
    reference_id,
    reference_code,
    withdrawal_id,
    wallet_transaction_id,
    amount,
    currency,
    external_bank_reference,
    transfer_description,
    destination_bank_code,
    destination_bank_name,
    destination_account_number,
    destination_account_holder,
    related_user_id,
    related_user_name,
    related_user_role,
    accepted_by_staff_id,
    evidence_uploaded_by_staff_id,
    confirmed_by_staff_id,
    evidence_url,
    transfer_status,
    transaction_status,
    reconciliation_status,
    transferred_at,
    created_at,
    updated_at
)
SELECT
    gen_random_uuid(),
    'SLFT-HIST-' || UPPER(SUBSTRING(REPLACE(w.id::text, '-', ''), 1, 12)),
    NULL,
    'NOT_RECORDED',
    NULL,
    NULL,
    NULL,
    'OUTFLOW',
    'USER_WITHDRAWAL',
    'WITHDRAWAL',
    w.id,
    w.request_code,
    w.id,
    (
        SELECT wt.id
        FROM wallet_transactions wt
        WHERE wt.reference_type = 'WITHDRAWAL'
          AND wt.reference_id = w.id
          AND wt.type = 'WITHDRAW'
        ORDER BY wt.created_at ASC
        LIMIT 1
    ),
    w.amount,
    'VND',
    w.bank_transaction_ref,
    'Backfill lịch sử rút tiền trước khi áp dụng ghi nhận tài khoản nguồn',
    w.bank_code,
    w.bank_name,
    w.account_number,
    w.account_holder_name,
    w.user_id,
    COALESCE(up.full_name, u.email),
    COALESCE(
        (
            SELECT r.code
            FROM user_roles ur
            JOIN roles r ON r.id = ur.role_id
            WHERE ur.user_id = w.user_id
            ORDER BY CASE r.code
                WHEN 'INSPECTION_CENTER' THEN 1
                WHEN 'INSPECTOR' THEN 2
                WHEN 'SELLER' THEN 3
                WHEN 'BUYER' THEN 4
                ELSE 5
            END
            LIMIT 1
        ),
        'UNKNOWN'
    ),
    w.accepted_by,
    w.evidence_uploaded_by,
    w.transferred_by,
    w.evidence_url,
    'RECORDED',
    'RECORDED',
    'NOT_RECORDED',
    COALESCE(w.transferred_at, w.updated_at, w.created_at),
    COALESCE(w.transferred_at, w.created_at, NOW()),
    NOW()
FROM wallet_withdrawals w
LEFT JOIN users u ON u.id = w.user_id
LEFT JOIN user_profiles up ON up.user_id = w.user_id
WHERE w.status IN ('TRANSFERRED_AWAITING_REVIEW', 'COMPLETED', 'DISPUTED', 'DISPUTE_PROCESSING', 'DISPUTE_RESOLVED')
  AND NOT EXISTS (
      SELECT 1
      FROM fund_source_transactions fst
      WHERE fst.withdrawal_id = w.id
        AND fst.transaction_status <> 'CANCELLED'
  );
