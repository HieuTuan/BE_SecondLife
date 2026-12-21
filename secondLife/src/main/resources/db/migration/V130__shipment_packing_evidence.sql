ALTER TABLE shipments
    ADD COLUMN IF NOT EXISTS packing_evidence_urls JSONB NOT NULL DEFAULT '[]'::jsonb;

ALTER TABLE report_evidence_uploads
    ADD COLUMN IF NOT EXISTS shipment_id UUID REFERENCES shipments(id);

CREATE INDEX IF NOT EXISTS idx_report_evidence_shipment
    ON report_evidence_uploads(shipment_id);
