-- V133: Add explicit delivery status and blocked reason to chat_messages
-- Rejected off-platform messages are stored with delivery_status = 'BLOCKED' so ONLY the sender
-- sees them marked red in their own chat timeline, while recipients, room previews, and split-message
-- checks strictly ignore blocked messages.

ALTER TABLE chat_messages
    ADD COLUMN IF NOT EXISTS delivery_status VARCHAR(20) NOT NULL DEFAULT 'SENT';

ALTER TABLE chat_messages
    ADD COLUMN IF NOT EXISTS blocked_reason TEXT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'chk_chat_messages_delivery_status'
    ) THEN
        ALTER TABLE chat_messages
            ADD CONSTRAINT chk_chat_messages_delivery_status
            CHECK (delivery_status IN ('SENT', 'BLOCKED'));
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_chat_messages_room_status_sent
    ON chat_messages (room_id, delivery_status, sent_at DESC);
