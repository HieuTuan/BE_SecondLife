package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record AdminChatSafetyViolationResponse(
        UUID id,
        UUID roomId,
        UUID postId,
        UUID senderId,
        String senderEmail,
        String senderName,
        String violationCode,
        String ruleLabel,
        String originalExcerpt,
        String normalizedExcerpt,
        String detectedPattern,
        int strikeNumber,
        Instant mutedUntil,
        Instant createdAt
) {
}
