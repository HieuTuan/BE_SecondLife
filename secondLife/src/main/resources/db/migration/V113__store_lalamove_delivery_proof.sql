ALTER TABLE shipments
    ADD COLUMN proof_of_delivery_status VARCHAR(20),
    ADD COLUMN proof_of_delivery_at TIMESTAMPTZ;
