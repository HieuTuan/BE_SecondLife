-- V125: Platform profit sweep (treasury transfer from operating/SePay source to OPERATING profit account)

ALTER TABLE fund_source_transactions
    DROP CONSTRAINT IF EXISTS chk_fund_source_tx_type;

ALTER TABLE fund_source_transactions
    DROP CONSTRAINT IF EXISTS ck_fund_source_tx_type;

ALTER TABLE fund_source_transactions
    ADD CONSTRAINT chk_fund_source_tx_type CHECK (
        transaction_type IN (
            'USER_WITHDRAWAL',
            'USER_DEPOSIT',
            'ORDER_BANK_PAYMENT',
            'LALAMOVE_PAYMENT',
            'LALAMOVE_TOPUP',
            'PROFIT_SWEEP_OUT',
            'PROFIT_SWEEP_IN',
            'OTHER_ADJUSTMENT'
        )
    );

CREATE TABLE IF NOT EXISTS platform_profit_sweeps (
    id UUID PRIMARY KEY,
    sweep_code VARCHAR(40) NOT NULL UNIQUE,
    from_source_account_id UUID NOT NULL REFERENCES platform_fund_source_accounts(id),
    to_source_account_id UUID NOT NULL REFERENCES platform_fund_source_accounts(id),
    amount NUMERIC(18, 2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(10) NOT NULL DEFAULT 'VND',
    bank_transaction_ref VARCHAR(120) NOT NULL,
    evidence_url TEXT,
    note TEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'RECORDED',
    outflow_transaction_id UUID REFERENCES fund_source_transactions(id),
    inflow_transaction_id UUID REFERENCES fund_source_transactions(id),
    swept_at TIMESTAMPTZ NOT NULL,
    created_by UUID NOT NULL REFERENCES users(id),
    cancelled_by UUID REFERENCES users(id),
    cancelled_at TIMESTAMPTZ,
    cancel_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_profit_sweep_distinct_accounts CHECK (from_source_account_id <> to_source_account_id),
    CONSTRAINT ck_profit_sweep_status CHECK (status IN ('RECORDED', 'CANCELLED'))
);

CREATE INDEX IF NOT EXISTS idx_profit_sweeps_status_swept_at
    ON platform_profit_sweeps (status, swept_at DESC, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_profit_sweeps_from_account
    ON platform_profit_sweeps (from_source_account_id);

CREATE INDEX IF NOT EXISTS idx_profit_sweeps_to_account
    ON platform_profit_sweeps (to_source_account_id);
