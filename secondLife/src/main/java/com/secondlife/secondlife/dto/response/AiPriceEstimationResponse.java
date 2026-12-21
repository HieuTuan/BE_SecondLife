package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Builder
public record AiPriceEstimationResponse(
        UUID estimateId,
        String requestId,
        BigDecimal fairPriceMin,
        BigDecimal fairPriceMax,
        BigDecimal suggestedPrice,
        String modelVersion,
        String expectedSellTime,
        Instant createdAt,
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
    public AiPriceEstimationResponse(
            UUID estimateId,
            String requestId,
            BigDecimal fairPriceMin,
            BigDecimal fairPriceMax,
            BigDecimal suggestedPrice,
            String modelVersion,
            String expectedSellTime,
            Instant createdAt) {
        this(estimateId, requestId, fairPriceMin, fairPriceMax, suggestedPrice, modelVersion,
                expectedSellTime, createdAt, null, null, null, false, false, null, null, 0, 0, 0, List.of());
    }
}
