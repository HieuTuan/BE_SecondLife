package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Builder
public record ChatSafetyStatusResponse(
        boolean moderationEnabled,
        boolean muted,
        Instant mutedUntil,
        long remainingMuteSeconds,
        int recentStrikeCount,
        int maxStrikesBeforeMute,
        int muteDurationMinutes,
        String bannerMessage,
        String newRoomDialogTitle,
        List<String> newRoomRules
) {
}
