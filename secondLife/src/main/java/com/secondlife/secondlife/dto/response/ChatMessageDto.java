package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.ChatMessageDeliveryStatus;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record ChatMessageDto(
    UUID id,
    UUID conversationId, // This is the roomId
    UUID senderId,
    String messageContent,
    Instant sentAt,
    ChatMessageDeliveryStatus deliveryStatus,
    boolean safetyWarning,
    String safetyWarningCode,
    String blockedReason
) {
    public ChatMessageDto(
            UUID id,
            UUID conversationId,
            UUID senderId,
            String messageContent,
            Instant sentAt) {
        this(id, conversationId, senderId, messageContent, sentAt,
                ChatMessageDeliveryStatus.SENT, false, null, null);
    }
}
