package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Builder
public record AiValuationPolicyResponse(
        UUID id,
        String policyKey,
        int minComparableSamples,
        int comparableLookbackDays,
        boolean googleSearchGroundingEnabled,
        int googleSearchCacheTtlHours,
        int googleSearchDailyLimit,
        long googleSearchUsedToday,
        int googleSearchTimeoutMs,
        boolean abstainWhenInsufficientEvidence,
        int maxGuardrailDeviationPercent,
        BigDecimal defaultAnnualDepreciationRate,
        UUID updatedBy,
        Instant updatedAt
) {
}
