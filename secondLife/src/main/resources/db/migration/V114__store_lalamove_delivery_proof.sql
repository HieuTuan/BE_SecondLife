ALTER TABLE shipments
    ADD COLUMN IF NOT EXISTS proof_of_delivery_status VARCHAR(20),
    ADD COLUMN IF NOT EXISTS proof_of_delivery_at TIMESTAMPTZ;
