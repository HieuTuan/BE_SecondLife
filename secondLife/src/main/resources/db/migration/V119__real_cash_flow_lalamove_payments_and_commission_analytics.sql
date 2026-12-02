-- V119: Real Cash Flow (SePay Inflow Backfill & OccurredAt), Lalamove Payments & Allocations, and Commission Analytics

-- 1. Extend fund_source_transactions with real occurred_at and business linkage columns
ALTER TABLE fund_source_transactions
    ADD COLUMN IF NOT EXISTS occurred_at TIMESTAMPTZ;

ALTER TABLE fund_source_transactions
    ADD COLUMN IF NOT EXISTS sepay_transaction_id BIGINT;

ALTER TABLE fund_source_transactions
    ADD COLUMN IF NOT EXISTS deposit_request_id UUID REFERENCES deposit_requests(id);

ALTER TABLE fund_source_transactions
    ADD COLUMN IF NOT EXISTS order_id UUID REFERENCES orders(id);

ALTER TABLE fund_source_transactions
    ADD COLUMN IF NOT EXISTS shipment_id UUID REFERENCES shipments(id);

ALTER TABLE fund_source_transactions
    ADD COLUMN IF NOT EXISTS lalamove_payment_id UUID;

UPDATE fund_source_transactions
SET occurred_at = COALESCE(transferred_at, created_at)
WHERE occurred_at IS NULL;

-- Drop both possible constraint names safely and recreate with Lalamove types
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
            'OTHER_ADJUSTMENT'
        )
    );

CREATE UNIQUE INDEX IF NOT EXISTS uq_fund_source_tx_sepay_tx_id
    ON fund_source_transactions (sepay_transaction_id)
    WHERE sepay_transaction_id IS NOT NULL AND transaction_status <> 'CANCELLED';

CREATE INDEX IF NOT EXISTS idx_fund_source_tx_occurred_at
    ON fund_source_transactions (occurred_at DESC, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_fund_source_tx_order_id
    ON fund_source_transactions (order_id);

CREATE INDEX IF NOT EXISTS idx_fund_source_tx_shipment_id
    ON fund_source_transactions (shipment_id);

CREATE INDEX IF NOT EXISTS idx_fund_source_tx_lalamove_payment_id
    ON fund_source_transactions (lalamove_payment_id);

-- 2. Idempotent backfill of historical SePay transfer receipts into fund_source_transactions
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
    sepay_transaction_id,
    deposit_request_id,
    order_id,
    amount,
    currency,
    external_bank_reference,
    transfer_description,
    related_user_id,
    related_user_name,
    related_user_role,
    transfer_status,
    transaction_status,
    reconciliation_status,
    occurred_at,
    transferred_at,
    created_at,
    updated_at
)
SELECT
    gen_random_uuid(),
    'SLFT-SEPAY-' || r.transaction_id::text,
    NULL,
    'NOT_RECORDED',
    'SePay / NOT_RECORDED',
    NULL,
    NULL,
    'INFLOW',
    CASE WHEN dr.order_id IS NOT NULL THEN 'ORDER_BANK_PAYMENT' ELSE 'USER_DEPOSIT' END,
    CASE WHEN dr.order_id IS NOT NULL THEN 'ORDER' ELSE 'DEPOSIT_REQUEST' END,
    COALESCE(dr.order_id, dr.id),
    r.code,
    r.transaction_id,
    dr.id,
    dr.order_id,
    r.amount,
    'VND',
    'SEPAY-' || r.transaction_id::text,
    CASE
        WHEN dr.order_id IS NOT NULL THEN 'Backfill chuyển khoản SePay thanh toán đơn hàng (' || r.code || ')'
        ELSE 'Backfill chuyển khoản SePay nạp ví (' || r.code || ')'
    END,
    dr.user_id,
    COALESCE(up.full_name, u.email),
    CASE
        WHEN dr.user_id IS NULL THEN NULL
        ELSE COALESCE(
            (
                SELECT rl.code
                FROM user_roles ur
                JOIN roles rl ON rl.id = ur.role_id
                WHERE ur.user_id = dr.user_id
                ORDER BY CASE rl.code
                    WHEN 'INSPECTION_CENTER' THEN 1
                    WHEN 'INSPECTOR' THEN 2
                    WHEN 'SELLER' THEN 3
                    WHEN 'BUYER' THEN 4
                    ELSE 5
                END
                LIMIT 1
            ),
            'UNKNOWN'
        )
    END,
    'RECORDED',
    'RECORDED',
    'PENDING_RECONCILIATION',
    r.received_at,
    r.received_at,
    r.received_at,
    NOW()
FROM sepay_transfer_receipts r
LEFT JOIN LATERAL (
    SELECT d.id, d.order_id, d.user_id
    FROM deposit_requests d
    WHERE d.sepay_transaction_id = r.transaction_id
       OR d.code = r.code
    ORDER BY CASE WHEN d.sepay_transaction_id = r.transaction_id THEN 0 ELSE 1 END, d.created_at ASC
    LIMIT 1
) dr ON TRUE
LEFT JOIN users u ON u.id = dr.user_id
LEFT JOIN user_profiles up ON up.user_id = dr.user_id
WHERE NOT EXISTS (
    SELECT 1
    FROM fund_source_transactions existing
    WHERE existing.sepay_transaction_id = r.transaction_id
      AND existing.transaction_status <> 'CANCELLED'
);

-- 3. Create lalamove_payments table
CREATE TABLE IF NOT EXISTS lalamove_payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_code VARCHAR(40) NOT NULL UNIQUE,
    payment_model VARCHAR(30) NOT NULL CHECK (payment_model IN ('PREPAID_TOPUP', 'PER_TRIP', 'INVOICE', 'OTHER')),
    provider_name VARCHAR(50) NOT NULL DEFAULT 'LALAMOVE',
    provider_account_label VARCHAR(120),
    source_account_id UUID REFERENCES platform_fund_source_accounts(id),
    source_account_code_snapshot VARCHAR(40),
    source_bank_name_snapshot VARCHAR(120),
    source_account_number_masked VARCHAR(50),
    source_account_holder_snapshot VARCHAR(150),
    amount NUMERIC(18, 2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'VND',
    external_bank_reference VARCHAR(120),
    invoice_number VARCHAR(120),
    payment_date TIMESTAMPTZ NOT NULL,
    evidence_url TEXT,
    note TEXT,
    fund_source_transaction_id UUID REFERENCES fund_source_transactions(id),
    status VARCHAR(30) NOT NULL DEFAULT 'RECORDED' CHECK (status IN ('RECORDED', 'CANCELLED', 'REVERSED')),
    reconciliation_status VARCHAR(30) NOT NULL DEFAULT 'PENDING_RECONCILIATION',
    recorded_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4. Create lalamove_payment_allocations table
CREATE TABLE IF NOT EXISTS lalamove_payment_allocations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lalamove_payment_id UUID NOT NULL REFERENCES lalamove_payments(id),
    shipment_id UUID NOT NULL REFERENCES shipments(id),
    order_id UUID REFERENCES orders(id),
    allocated_amount NUMERIC(18, 2) NOT NULL CHECK (allocated_amount > 0),
    note TEXT,
    created_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_lalamove_payment_shipment UNIQUE (lalamove_payment_id, shipment_id)
);

CREATE INDEX IF NOT EXISTS idx_lalamove_payments_payment_date
    ON lalamove_payments (payment_date DESC);

CREATE INDEX IF NOT EXISTS idx_lalamove_payment_allocations_shipment
    ON lalamove_payment_allocations (shipment_id);

CREATE INDEX IF NOT EXISTS idx_lalamove_payment_allocations_payment
    ON lalamove_payment_allocations (lalamove_payment_id);
