package com.secondlife.secondlife.service;

import com.secondlife.secondlife.entity.AiValuationPolicy;
import com.secondlife.secondlife.enums.ValuationConfidenceLevel;
import com.secondlife.secondlife.integration.ai.AiPriceProvider;

import java.math.BigDecimal;

public interface ValuationGuardrailService {

    boolean shouldAbstain(ValuationEvidenceRetrievalService.ValuationEvidenceBundle bundle, AiValuationPolicy policy);

    GuardrailDecision evaluate(
            AiPriceProvider.PriceSuggestion rawSuggestion,
            ValuationEvidenceRetrievalService.ValuationEvidenceBundle bundle,
            AiValuationPolicy policy);

    record GuardrailDecision(
            BigDecimal finalMin,
            BigDecimal finalMax,
            BigDecimal finalSuggested,
            ValuationConfidenceLevel confidenceLevel,
            int confidenceScore,
            boolean guardrailApplied,
            String guardrailNote
    ) {
    }
}
