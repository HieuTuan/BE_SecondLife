package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.entity.AiValuationPolicy;
import com.secondlife.secondlife.enums.ValuationConfidenceLevel;
import com.secondlife.secondlife.enums.ValuationPricingRegime;
import com.secondlife.secondlife.integration.ai.AiPriceProvider;
import com.secondlife.secondlife.service.ValuationEvidenceRetrievalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValuationGuardrailServiceImplTest {

    private ValuationGuardrailServiceImpl service;
    private AiValuationPolicy policy;

    @BeforeEach
    void setUp() {
        service = new ValuationGuardrailServiceImpl();
        policy = new AiValuationPolicy();
        policy.setMaxGuardrailDeviationPercent(35);
        policy.setAbstainWhenInsufficientEvidence(true);
    }

    @Test
    @DisplayName("Abstains honestly when 0 evidence across all 3 tiers and policy abstain enabled")
    void abstainsWhenZeroEvidence() {
        var emptyBundle = bundle(ValuationPricingRegime.STANDARD_DEPRECIATION, 0, 0, 0, 0.0, false, 0, 0, null, null, false, 0.0);
        assertTrue(service.shouldAbstain(emptyBundle, policy));

        policy.setAbstainWhenInsufficientEvidence(false);
        assertFalse(service.shouldAbstain(emptyBundle, policy));
    }

    @Test
    @DisplayName("Abstains honestly when Tier 1 is not anchor-eligible and no Tier 2/3 exists; caps secondary Tier 1 confidence to <= 10")
    void abstainsWhenOnlySingleWeakActiveListingExists() {
        policy.setMinComparableSamples(3);
        var weakActiveBundle = bundle(ValuationPricingRegime.STANDARD_DEPRECIATION,
                1, 0, 0, 0.45, false, 0, 0, null, null, false, 0.0);
        assertTrue(service.shouldAbstain(weakActiveBundle, policy));

        // Strong completed/sold match (tier1AnchorEligible = true) is allowed
        var strongCompletedBundle = bundle(ValuationPricingRegime.STANDARD_DEPRECIATION,
                1, 1, 1, 0.85, true, 0, 0, new BigDecimal("4200000"), null, false, 0.0);
        assertFalse(service.shouldAbstain(strongCompletedBundle, policy));

        // Secondary weak Tier 1 paired with Tier 3 (2 web sources -> 20 pts) only adds <= 10 pts (total <= 30)
        var weakTier1WithWeb = bundle(ValuationPricingRegime.STANDARD_DEPRECIATION,
                2, 0, 0, 0.50, false, 0, 2, new BigDecimal("9500000"), null, false, 0.0);
        assertFalse(service.shouldAbstain(weakTier1WithWeb, policy));
        var decision = service.evaluate(
                new AiPriceProvider.PriceSuggestion(new BigDecimal("8500000"), new BigDecimal("10500000"), new BigDecimal("9500000"), null, "gemma"),
                weakTier1WithWeb, policy);
        assertEquals(30, decision.confidenceScore()); // 10 (capped secondary Tier 1) + 20 (Tier 3)
    }

    @Test
    @DisplayName("STANDARD_DEPRECIATION clamps hallucinated LLM price to upper bound and 95% new retail cap")
    void standardDepreciationClampsHallucinatedHighPrice() {
        var b = bundle(ValuationPricingRegime.STANDARD_DEPRECIATION, 4, 4, 4, 1.0, true, 1, 0,
                new BigDecimal("5000000"), new BigDecimal("7000000"), true, 0.10);
        var raw = new AiPriceProvider.PriceSuggestion(
                new BigDecimal("8500000"), new BigDecimal("11000000"), new BigDecimal("9500000"), null, "gemma");

        var decision = service.evaluate(raw, b, policy);

        assertTrue(decision.guardrailApplied());
        assertTrue(decision.finalMax().compareTo(new BigDecimal("6650000")) <= 0); // <= 95% of 7M
        assertTrue(decision.finalSuggested().compareTo(decision.finalMax()) <= 0);
        assertEquals(ValuationConfidenceLevel.HIGH, decision.confidenceLevel());
        assertNotNull(decision.guardrailNote());
    }

    @Test
    @DisplayName("APPRECIATING_OR_COLLECTIBLE disables depreciation/ceiling and allows appreciation above retail price")
    void appreciatingCollectibleAllowsPriceAboveOriginalRetail() {
        var b = bundle(ValuationPricingRegime.APPRECIATING_OR_COLLECTIBLE, 0, 0, 0, 0.0, false, 1, 2,
                new BigDecimal("30000000"), new BigDecimal("24000000"), true, 0.12);
        var raw = new AiPriceProvider.PriceSuggestion(
                new BigDecimal("26000000"), new BigDecimal("35000000"), new BigDecimal("31000000"), null, "gemma");

        var decision = service.evaluate(raw, b, policy);

        assertFalse(decision.guardrailApplied());
        assertEquals(0, decision.finalSuggested().compareTo(new BigDecimal("31000000")));
        assertTrue(decision.finalSuggested().compareTo(b.newRetailPrice()) > 0);
        assertNotNull(decision.guardrailNote());
        assertTrue(decision.guardrailNote().contains("Hàng sưu tầm"));
    }

    private ValuationEvidenceRetrievalService.ValuationEvidenceBundle bundle(
            ValuationPricingRegime regime,
            int comp,
            int strongComp,
            int completedComp,
            double maxMatchWeight,
            boolean tier1AnchorEligible,
            int bench,
            int web,
            BigDecimal anchor,
            BigDecimal newRetail,
            boolean exactBench,
            double spread) {
        return new ValuationEvidenceRetrievalService.ValuationEvidenceBundle(
                regime,
                new BigDecimal("0.1500"),
                comp,
                strongComp,
                completedComp,
                maxMatchWeight,
                tier1AnchorEligible,
                bench,
                web,
                exactBench,
                false,
                anchor,
                anchor,
                anchor,
                anchor,
                anchor,
                anchor,
                newRetail,
                null,
                null,
                anchor,
                anchor,
                anchor,
                spread,
                List.of(),
                "summary",
                "block"
        );
    }
}
