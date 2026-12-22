package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.util.Map;

@Builder
public record AdminChatSafetySummaryResponse(
        long totalViolations,
        long violationsLast24Hours,
        long activeMutedUsers,
        Map<String, Long> countByViolationCode
) {
}
