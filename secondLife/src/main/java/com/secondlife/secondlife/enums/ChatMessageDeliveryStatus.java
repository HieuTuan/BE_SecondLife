package com.secondlife.secondlife.enums;

/**
 * Delivery status of a chat message.
 * SENT: Delivered normally and visible to both participants.
 * BLOCKED: Rejected by anti-bypass moderation; visible ONLY to the sender with a red warning indicator.
 */
public enum ChatMessageDeliveryStatus {
    SENT,
    BLOCKED
}
