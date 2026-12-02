-- V120: Lalamove Sandbox Automatic PER_TRIP Corporate Payment Account Seed & Historical Backfill

-- 1. Idempotently seed default Lalamove corporate payment account
INSERT INTO platform_fund_source_accounts (
    id,
    internal_code,
    bank_code,
    bank_name,
    account_holder_name,
    account_number,
    account_type,
    purpose,
    allow_staff_withdrawal,
    status,
    note,
    created_at,
    updated_at
)
VALUES (
    gen_random_uuid(),
    'SL-LALAMOVE-PAY',
    'LALAMOVE_CORP',
    'SecondLife Corporate Shipping Account (Lalamove)',
    'CONG TY SECONDLIFE - QUY CHI VAN CHUYEN',
    'SL-LALAMOVE-SANDBOX-01',
    'PAYMENT',
    'OUTFLOW_ONLY',
    FALSE,
    'ACTIVE',
    'Tài khoản nguồn chuyên chi thanh toán cước vận chuyển Lalamove theo chuyến (Sandbox / Demo)',
    NOW(),
    NOW()
)
ON CONFLICT (internal_code) DO NOTHING;

-- 2. Idempotently backfill historical DELIVERED Lalamove shipments (non-cash) with 1-1 PER_TRIP payments
DO $$
DECLARE
    v_acc RECORD;
    v_acc_masked VARCHAR(50);
    rec RECORD;
    v_effective_fee NUMERIC(18, 2);
    v_payment_date TIMESTAMPTZ;
    v_payment_id UUID;
    v_tx_id UUID;
    v_ref VARCHAR(120);
BEGIN
    SELECT id, internal_code, bank_name, account_number, account_holder_name
    INTO v_acc
    FROM platform_fund_source_accounts
    WHERE internal_code = 'SL-LALAMOVE-PAY'
      AND status = 'ACTIVE'
    LIMIT 1;

    IF NOT FOUND THEN
        RETURN;
    END IF;

    v_acc_masked := CASE
        WHEN LENGTH(TRIM(v_acc.account_number)) <= 4 THEN '****' || TRIM(v_acc.account_number)
        ELSE '****' || RIGHT(TRIM(v_acc.account_number), 4)
    END;

    FOR rec IN
        SELECT
            s.id,
            s.order_id,
            s.order_code,
            s.actual_fee,
            s.quoted_fee,
            s.delivered_at,
            s.last_fee_event_at,
            s.updated_at,
            s.created_at,
            o.paid_at AS order_paid_at
        FROM shipments s
        LEFT JOIN orders o ON o.id = s.order_id
        WHERE UPPER(COALESCE(s.provider, 'LALAMOVE')) = 'LALAMOVE'
          AND s.status = 'DELIVERED'
          AND s.cash_payer_id IS NULL
          AND COALESCE(s.actual_fee, s.quoted_fee, 0) > 0
          AND NOT EXISTS (
              SELECT 1
              FROM lalamove_payment_allocations lpa
              JOIN lalamove_payments lp ON lp.id = lpa.lalamove_payment_id
              WHERE lpa.shipment_id = s.id
                AND lp.status <> 'CANCELLED'
          )
    LOOP
        v_effective_fee := ROUND(COALESCE(rec.actual_fee, rec.quoted_fee), 2);
        v_payment_date := GREATEST(
            COALESCE(rec.delivered_at, rec.last_fee_event_at, rec.updated_at, rec.created_at),
            COALESCE(rec.order_paid_at, rec.created_at)
        );
        v_payment_id := gen_random_uuid();
        v_tx_id := gen_random_uuid();
        v_ref := 'LLM-TRIP-' || COALESCE(
            NULLIF(TRIM(rec.order_code), ''),
            UPPER(LEFT(REPLACE(rec.id::text, '-', ''), 10))
        );

        IF EXISTS (
            SELECT 1
            FROM fund_source_transactions fst
            WHERE fst.source_account_id = v_acc.id
              AND fst.external_bank_reference = v_ref
              AND fst.transaction_status <> 'CANCELLED'
        ) THEN
            v_ref := LEFT(v_ref, 100) || '-' || UPPER(LEFT(REPLACE(rec.id::text, '-', ''), 8));
        END IF;

        -- Insert fund_source_transactions first (lalamove_payments.fund_source_transaction_id references fund_source_transactions.id)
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
            order_id,
            shipment_id,
            lalamove_payment_id,
            amount,
            currency,
            external_bank_reference,
            transfer_description,
            destination_bank_code,
            destination_bank_name,
            destination_account_holder,
            transfer_status,
            transaction_status,
            reconciliation_status,
            reconciled_at,
            reconciliation_note,
            occurred_at,
            transferred_at,
            created_at,
            updated_at
        )
        VALUES (
            v_tx_id,
            'FST-LLM-' || UPPER(LEFT(REPLACE(v_tx_id::text, '-', ''), 10)),
            v_acc.id,
            v_acc.internal_code,
            v_acc.bank_name,
            v_acc_masked,
            v_acc.account_holder_name,
            'OUTFLOW',
            'LALAMOVE_PAYMENT',
            'SHIPMENT',
            rec.id,
            v_ref,
            rec.order_id,
            rec.id,
            v_payment_id,
            v_effective_fee,
            'VND',
            v_ref,
            'Tự động thanh toán cước Lalamove theo chuyến (Sandbox) - Vận đơn ' || v_ref,
            'LALAMOVE',
            'Lalamove Vietnam',
            'Lalamove Corporate Billing',
            'RECORDED',
            'RECORDED',
            'RECONCILED',
            v_payment_date,
            'Tự động đối soát theo chuyến Lalamove Sandbox',
            v_payment_date,
            v_payment_date,
            v_payment_date,
            NOW()
        );

        INSERT INTO lalamove_payments (
            id,
            payment_code,
            payment_model,
            provider_name,
            provider_account_label,
            source_account_id,
            source_account_code_snapshot,
            source_bank_name_snapshot,
            source_account_number_masked,
            source_account_holder_snapshot,
            amount,
            currency,
            external_bank_reference,
            payment_date,
            note,
            fund_source_transaction_id,
            status,
            reconciliation_status,
            created_at,
            updated_at
        )
        VALUES (
            v_payment_id,
            'LLM-' || UPPER(LEFT(REPLACE(v_payment_id::text, '-', ''), 10)),
            'PER_TRIP',
            'LALAMOVE',
            'LALAMOVE_SANDBOX_CORP',
            v_acc.id,
            v_acc.internal_code,
            v_acc.bank_name,
            v_acc_masked,
            v_acc.account_holder_name,
            v_effective_fee,
            'VND',
            v_ref,
            v_payment_date,
            'Tự động thanh toán cước Lalamove theo chuyến khi giao thành công (Sandbox)',
            v_tx_id,
            'RECORDED',
            'RECONCILED',
            v_payment_date,
            NOW()
        );

        INSERT INTO lalamove_payment_allocations (
            id,
            lalamove_payment_id,
            shipment_id,
            order_id,
            allocated_amount,
            note,
            created_at
        )
        VALUES (
            gen_random_uuid(),
            v_payment_id,
            rec.id,
            rec.order_id,
            v_effective_fee,
            'Phân bổ 1-1 tự động theo chuyến Lalamove Sandbox',
            v_payment_date
        );
    END LOOP;
END $$;
