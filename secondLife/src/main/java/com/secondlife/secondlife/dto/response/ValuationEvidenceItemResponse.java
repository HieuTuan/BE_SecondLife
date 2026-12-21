package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;

@Builder
public record ValuationEvidenceItemResponse(
        String sourceTier,
        String title,
        BigDecimal priceMin,
        BigDecimal priceMax,
        BigDecimal referencePrice,
        String sourceName,
        String sourceUrl,
        Instant recordedAt,
        Double similarityScore
) {
}
