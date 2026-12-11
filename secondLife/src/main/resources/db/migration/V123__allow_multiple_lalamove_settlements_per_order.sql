-- Allow multiple LALAMOVE_SETTLEMENT entries referencing the same order_id
-- (e.g., forward + return/rebooked shipments). Per-shipment idempotency is
-- enforced by uq_system_wallet_lalamove_shipment_settlement on (shipment_id).

DROP INDEX IF EXISTS uq_system_wallet_order_non_return_entry;

CREATE UNIQUE INDEX uq_system_wallet_order_non_return_entry
    ON system_wallet_transactions (order_id, type)
    WHERE order_id IS NOT NULL AND type NOT IN ('RETURN_SHIPPING_FEE', 'LALAMOVE_SETTLEMENT');
