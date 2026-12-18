package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

@Builder
public record AiDirectPriceEstimateResponse(
        BigDecimal fairPriceMin,
        BigDecimal fairPriceMax,
        BigDecimal suggestedPrice,
        String expectedSellTime,
        String modelVersion,
        String confidenceLevel,
        Integer confidenceScore,
        String pricingRegime,
        boolean abstained,
        boolean guardrailApplied,
        String guardrailNote,
        String evidenceSummary,
        int comparableCount,
        int benchmarkCount,
        int webSourceCount,
        List<ValuationEvidenceItemResponse> evidences
) {
    public AiDirectPriceEstimateResponse(
            BigDecimal fairPriceMin,
            BigDecimal fairPriceMax,
            BigDecimal suggestedPrice,
            String expectedSellTime,
            String modelVersion) {
        this(fairPriceMin, fairPriceMax, suggestedPrice, expectedSellTime, modelVersion,
                null, null, null, false, false, null, null, 0, 0, 0, List.of());
    }
}
