package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.response.ValuationEvidenceItemResponse;
import com.secondlife.secondlife.entity.AiValuationPolicy;
import com.secondlife.secondlife.enums.ValuationPricingRegime;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface ValuationEvidenceRetrievalService {

    ValuationEvidenceBundle retrieve(ValuationQuery query, AiValuationPolicy policy);

    record ValuationQuery(
            UUID excludePostId,
            UUID categoryId,
            UUID itemId,
            String categoryName,
            String itemName,
            String brand,
            String title,
            String description,
            String itemCondition
    ) {
    }

    record ValuationEvidenceBundle(
            ValuationPricingRegime pricingRegime,
            BigDecimal annualDepreciationRate,
            int comparableCount,
            int strongComparableCount,
            int completedComparableCount,
            double maxComparableMatchWeight,
            boolean tier1AnchorEligible,
            int benchmarkCount,
            int webSourceCount,
            boolean exactBenchmarkMatch,
            boolean webCacheHit,
            BigDecimal comparableP25,
            BigDecimal comparableMedian,
            BigDecimal comparableP75,
            BigDecimal comparableWeightedAnchor,
            BigDecimal benchmarkMin,
            BigDecimal benchmarkMax,
            BigDecimal newRetailPrice,
            BigDecimal webMin,
            BigDecimal webMax,
            BigDecimal combinedAnchorMin,
            BigDecimal combinedAnchorMedian,
            BigDecimal combinedAnchorMax,
            double crossTierSpreadRatio,
            List<ValuationEvidenceItemResponse> evidences,
            String evidenceSummary,
            String promptGroundingBlock
    ) {
        public int totalEvidenceCount() {
            return comparableCount + benchmarkCount + webSourceCount;
        }
    }
}
