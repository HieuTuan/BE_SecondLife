package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpdateAiValuationPolicyRequest(
        @NotNull @Min(1) @Max(30) Integer minComparableSamples,
        @NotNull @Min(14) @Max(730) Integer comparableLookbackDays,
        @NotNull Boolean googleSearchGroundingEnabled,
        @NotNull @Min(1) @Max(720) Integer googleSearchCacheTtlHours,
        @NotNull @Min(1) @Max(10000) Integer googleSearchDailyLimit,
        @NotNull @Min(2000) @Max(30000) Integer googleSearchTimeoutMs,
        @NotNull Boolean abstainWhenInsufficientEvidence,
        @NotNull @Min(10) @Max(100) Integer maxGuardrailDeviationPercent,
        @NotNull @DecimalMin("0.0100") @DecimalMax("0.8000") BigDecimal defaultAnnualDepreciationRate
) {
}
