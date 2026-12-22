package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record AdminChatUserSafetyStateResponse(
        UUID userId,
        String email,
        String fullName,
        boolean muted,
        Instant mutedUntil,
        long remainingMuteSeconds,
        int recentViolationCount,
        int totalViolations,
        Instant lastViolationAt,
        String lastViolationCode,
        Instant unmutedAt,
        String unmuteReason
) {
}
