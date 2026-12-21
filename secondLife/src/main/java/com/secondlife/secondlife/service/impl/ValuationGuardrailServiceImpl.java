package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.entity.AiValuationPolicy;
import com.secondlife.secondlife.enums.ValuationConfidenceLevel;
import com.secondlife.secondlife.enums.ValuationPricingRegime;
import com.secondlife.secondlife.integration.ai.AiPriceProvider;
import com.secondlife.secondlife.service.ValuationEvidenceRetrievalService;
import com.secondlife.secondlife.service.ValuationGuardrailService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class ValuationGuardrailServiceImpl implements ValuationGuardrailService {

    @Override
    public boolean shouldAbstain(
            ValuationEvidenceRetrievalService.ValuationEvidenceBundle bundle,
            AiValuationPolicy policy) {
        if (bundle == null || policy == null || !policy.isAbstainWhenInsufficientEvidence()) {
            return false;
        }
        boolean noExternalAnchor = bundle.benchmarkCount() == 0 && bundle.webSourceCount() == 0;
        return bundle.totalEvidenceCount() == 0 || (noExternalAnchor && !bundle.tier1AnchorEligible());
    }

    @Override
    public GuardrailDecision evaluate(
            AiPriceProvider.PriceSuggestion rawSuggestion,
            ValuationEvidenceRetrievalService.ValuationEvidenceBundle bundle,
            AiValuationPolicy policy) {
        BigDecimal finalMin = roundToThousand(rawSuggestion.min());
        BigDecimal finalMax = roundToThousand(rawSuggestion.max());
        BigDecimal finalSuggested = roundToThousand(rawSuggestion.suggested());
        boolean guardrailApplied = false;
        List<String> notes = new ArrayList<>();

        ValuationPricingRegime regime = bundle != null && bundle.pricingRegime() != null
                ? bundle.pricingRegime()
                : ValuationPricingRegime.STANDARD_DEPRECIATION;

        BigDecimal anchor = bundle != null ? bundle.combinedAnchorMedian() : null;
        BigDecimal delta = BigDecimal.valueOf(Math.max(10, policy.getMaxGuardrailDeviationPercent()))
                .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);

        if (regime == ValuationPricingRegime.APPRECIATING_OR_COLLECTIBLE) {
            // Do NOT apply annual depreciation or purchase-price ceiling for appreciating/collectible assets
            notes.add("Áp dụng chế độ Hàng sưu tầm / có thể tăng giá (không ép khấu hao theo năm và không khóa trần giá mua gốc). Giá có thể biến động mạnh theo độ hiếm và nguyên bản.");
            if (anchor != null && anchor.signum() > 0 && finalMax.subtract(finalMin).divide(anchor, 4, RoundingMode.HALF_UP).doubleValue() > 0.40) {
                notes.add("Biên độ thị trường rộng (>40%), khuyến nghị tham khảo thêm kiểm định chuyên gia.");
            }
        } else if (anchor != null && anchor.signum() > 0) {
            BigDecimal lower = roundToThousand(anchor.multiply(BigDecimal.ONE.subtract(delta)));
            BigDecimal upper = roundToThousand(anchor.multiply(BigDecimal.ONE.add(delta)));
            if (lower.signum() <= 0) {
                lower = new BigDecimal("10000");
            }

            if (regime == ValuationPricingRegime.STANDARD_DEPRECIATION
                    && bundle.newRetailPrice() != null
                    && bundle.newRetailPrice().signum() > 0) {
                BigDecimal usedCeiling = roundToThousand(bundle.newRetailPrice().multiply(new BigDecimal("0.95")));
                if (upper.compareTo(usedCeiling) > 0) {
                    upper = usedCeiling;
                }
            }

            if (finalSuggested.compareTo(lower) < 0) {
                finalSuggested = lower;
                guardrailApplied = true;
                notes.add("Guardrail đã nâng giá gợi ý về biên dưới bằng chứng thị trường (-"
                        + policy.getMaxGuardrailDeviationPercent() + "%).");
            } else if (finalSuggested.compareTo(upper) > 0) {
                finalSuggested = upper;
                guardrailApplied = true;
                notes.add("Guardrail đã điều chỉnh giá gợi ý không vượt biên trên bằng chứng thị trường (+"
                        + policy.getMaxGuardrailDeviationPercent() + "%).");
            }

            if (finalMin.compareTo(finalSuggested) > 0) {
                finalMin = roundToThousand(finalSuggested.multiply(new BigDecimal("0.90")));
            }
            if (finalMax.compareTo(finalSuggested) < 0) {
                finalMax = roundToThousand(finalSuggested.multiply(new BigDecimal("1.10")));
            }
            if (regime == ValuationPricingRegime.STANDARD_DEPRECIATION
                    && bundle.newRetailPrice() != null
                    && bundle.newRetailPrice().signum() > 0) {
                BigDecimal usedCeiling = roundToThousand(bundle.newRetailPrice().multiply(new BigDecimal("0.95")));
                if (finalMax.compareTo(usedCeiling) > 0) {
                    finalMax = usedCeiling;
                    if (finalSuggested.compareTo(finalMax) > 0) finalSuggested = finalMax;
                    if (finalMin.compareTo(finalSuggested) > 0) finalMin = finalSuggested;
                    guardrailApplied = true;
                    notes.add("Áp dụng trần hàng đã qua sử dụng không vượt quá 95% giá bán mới tham chiếu.");
                }
            }
        }

        // Ensure ordering invariant min <= suggested <= max
        if (finalMin.compareTo(finalSuggested) > 0) finalMin = finalSuggested;
        if (finalMax.compareTo(finalSuggested) < 0) finalMax = finalSuggested;

        // Compute transparent Confidence Score (0-100)
        int score = computeConfidenceScore(bundle, regime, guardrailApplied);
        ValuationConfidenceLevel level;
        if (bundle == null || bundle.totalEvidenceCount() == 0) {
            level = score > 0 ? ValuationConfidenceLevel.LOW : ValuationConfidenceLevel.INSUFFICIENT_DATA;
        } else if (score >= 75) {
            level = ValuationConfidenceLevel.HIGH;
        } else if (score >= 50) {
            level = ValuationConfidenceLevel.MEDIUM;
        } else {
            level = ValuationConfidenceLevel.LOW;
        }

        String guardrailNote = notes.isEmpty() ? null : String.join(" ", notes);
        return new GuardrailDecision(finalMin, finalMax, finalSuggested, level, score, guardrailApplied, guardrailNote);
    }

    private int computeConfidenceScore(
            ValuationEvidenceRetrievalService.ValuationEvidenceBundle bundle,
            ValuationPricingRegime regime,
            boolean guardrailApplied) {
        if (bundle == null || bundle.totalEvidenceCount() == 0) {
            return 15; // Only when abstain is disabled by admin
        }
        int sComp = bundle.tier1AnchorEligible()
                ? Math.min(50, bundle.comparableCount() * 15)
                : Math.min(10, bundle.comparableCount() * 5);
        int sBench = bundle.benchmarkCount() == 0 ? 0 : (bundle.exactBenchmarkMatch() ? 30 : 20);
        int sWeb = Math.min(20, bundle.webSourceCount() * 10);

        int sConsistency = 0;
        int activeTiers = (bundle.tier1AnchorEligible() && bundle.comparableCount() > 0 ? 1 : 0)
                + (bundle.benchmarkCount() > 0 ? 1 : 0)
                + (bundle.webSourceCount() > 0 ? 1 : 0);
        if (activeTiers >= 2 && bundle.crossTierSpreadRatio() <= 0.20) {
            sConsistency += 10;
        }
        if (regime == ValuationPricingRegime.APPRECIATING_OR_COLLECTIBLE || guardrailApplied) {
            sConsistency -= 15;
        }

        int raw = sComp + sBench + sWeb + sConsistency;
        return Math.max(10, Math.min(100, raw));
    }

    private BigDecimal roundToThousand(BigDecimal value) {
        if (value == null) return BigDecimal.ZERO;
        BigDecimal rounded = value.divide(BigDecimal.valueOf(1000), 0, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(1000));
        return rounded.compareTo(BigDecimal.valueOf(1000)) < 0
                ? BigDecimal.valueOf(1000).setScale(2, RoundingMode.UNNECESSARY)
                : rounded.setScale(2, RoundingMode.UNNECESSARY);
    }
}
