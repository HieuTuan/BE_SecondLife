ALTER TABLE shipments ADD COLUMN lalamove_status_checked_at TIMESTAMPTZ;

CREATE INDEX idx_shipments_lalamove_status_checked_at
    ON shipments (lalamove_status_checked_at)
    WHERE lalamove_status_checked_at IS NOT NULL;
