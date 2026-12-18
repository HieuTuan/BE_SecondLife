package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Builder
public record AdminValuationAuditLogResponse(
        UUID estimateId,
        UUID listingId,
        String listingTitle,
        String itemName,
        String brand,
        BigDecimal fairPriceMin,
        BigDecimal fairPriceMax,
        BigDecimal suggestedPrice,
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
        List<ValuationEvidenceItemResponse> evidences,
        Instant createdAt
) {
}
