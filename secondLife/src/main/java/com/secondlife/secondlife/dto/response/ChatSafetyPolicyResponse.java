package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record ChatSafetyPolicyResponse(
        UUID id,
        String policyKey,
        boolean enabled,
        int maxStrikesBeforeMute,
        int strikeWindowMinutes,
        int muteDurationMinutes,
        boolean splitMessageCheckEnabled,
        int splitMessageHistoryCount,
        int splitMessageWindowMinutes,
        UUID updatedBy,
        Instant updatedAt
) {
}
