package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.AiDirectPriceEstimateRequest;
import com.secondlife.secondlife.dto.response.AiDirectPriceEstimateResponse;
import com.secondlife.secondlife.entity.AiValuationPolicy;
import com.secondlife.secondlife.enums.ValuationConfidenceLevel;
import com.secondlife.secondlife.integration.ai.AiPriceProvider;
import com.secondlife.secondlife.mapper.AiPriceEstimationMapper;
import com.secondlife.secondlife.service.AiValuationPolicyService;
import com.secondlife.secondlife.service.DirectPriceEstimationService;
import com.secondlife.secondlife.service.ValuationEvidenceRetrievalService;
import com.secondlife.secondlife.service.ValuationGuardrailService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DirectPriceEstimationServiceImpl implements DirectPriceEstimationService {

    private final AiPriceProvider aiPriceProvider;
    private final ObjectMapper objectMapper;
    private final AiPriceEstimationMapper mapper;

    private AiValuationPolicyService policyService;
    private ValuationEvidenceRetrievalService evidenceRetrievalService;
    private ValuationGuardrailService guardrailService;

    @Autowired(required = false)
    public void setPolicyService(AiValuationPolicyService policyService) {
        this.policyService = policyService;
    }

    @Autowired(required = false)
    public void setEvidenceRetrievalService(ValuationEvidenceRetrievalService evidenceRetrievalService) {
        this.evidenceRetrievalService = evidenceRetrievalService;
    }

    @Autowired(required = false)
    public void setGuardrailService(ValuationGuardrailService guardrailService) {
        this.guardrailService = guardrailService;
    }

    @Override
    public AiDirectPriceEstimateResponse estimatePrice(AiDirectPriceEstimateRequest request) {
        AiValuationPolicy policy = policyService != null ? policyService.getActivePolicyEntity() : null;
        ValuationEvidenceRetrievalService.ValuationEvidenceBundle bundle = null;
        if (evidenceRetrievalService != null && policy != null) {
            bundle = evidenceRetrievalService.retrieve(
                    new ValuationEvidenceRetrievalService.ValuationQuery(
                            null, null, null,
                            request.category(),
                            request.model(),
                            request.brand(),
                            request.title(),
                            request.description(),
                            request.itemCondition()),
                    policy);
        }

        if (bundle != null && guardrailService != null && policy != null
                && guardrailService.shouldAbstain(bundle, policy)) {
            return AiDirectPriceEstimateResponse.builder()
                    .modelVersion("hybrid-rag-abstain")
                    .confidenceLevel(ValuationConfidenceLevel.INSUFFICIENT_DATA.name())
                    .confidenceScore(0)
                    .pricingRegime(bundle.pricingRegime().name())
                    .abstained(true)
                    .guardrailApplied(true)
                    .guardrailNote(bundle.totalEvidenceCount() == 0
                            ? "Chưa đủ dữ liệu thị trường đáng tin cậy ở cả 3 tầng nguồn; vui lòng tự nhập mức giá mong muốn."
                            : "Chỉ tìm thấy ít tin tham khảo chưa đủ độ khớp/tin cậy để định giá chính xác; vui lòng tự nhập mức giá mong muốn.")
                    .evidenceSummary(bundle.evidenceSummary())
                    .comparableCount(bundle.comparableCount())
                    .benchmarkCount(bundle.benchmarkCount())
                    .webSourceCount(bundle.webSourceCount())
                    .evidences(bundle.evidences())
                    .build();
        }

        String snapshot = buildSnapshot(request, bundle != null ? bundle.promptGroundingBlock() : null);
        AiPriceProvider.PriceSuggestion suggestion;
        if (request.imageUrls() != null && !request.imageUrls().isEmpty()) {
            suggestion = aiPriceProvider.estimate(snapshot, request.imageUrls());
        } else {
            suggestion = aiPriceProvider.estimate(snapshot);
        }

        if (bundle == null || guardrailService == null || policy == null) {
            return mapper.toResponse(suggestion);
        }

        ValuationGuardrailService.GuardrailDecision decision = guardrailService.evaluate(suggestion, bundle, policy);
        return AiDirectPriceEstimateResponse.builder()
                .fairPriceMin(decision.finalMin())
                .fairPriceMax(decision.finalMax())
                .suggestedPrice(decision.finalSuggested())
                .expectedSellTime(suggestion.expectedSellTime())
                .modelVersion(suggestion.modelVersion())
                .confidenceLevel(decision.confidenceLevel().name())
                .confidenceScore(decision.confidenceScore())
                .pricingRegime(bundle.pricingRegime().name())
                .abstained(false)
                .guardrailApplied(decision.guardrailApplied())
                .guardrailNote(decision.guardrailNote())
                .evidenceSummary(bundle.evidenceSummary())
                .comparableCount(bundle.comparableCount())
                .benchmarkCount(bundle.benchmarkCount())
                .webSourceCount(bundle.webSourceCount())
                .evidences(bundle.evidences())
                .build();
    }

    private String buildSnapshot(AiDirectPriceEstimateRequest request, String groundingEvidence) {
        try {
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("title", request.title());
            if (request.category() != null) snapshot.put("category", request.category());
            if (request.brand() != null) snapshot.put("brand", request.brand());
            if (request.model() != null) snapshot.put("model", request.model());
            if (request.itemCondition() != null) snapshot.put("itemCondition", request.itemCondition());
            if (request.description() != null) snapshot.put("description", request.description());
            if (request.imageUrls() != null) snapshot.put("imageUrls", request.imageUrls());
            if (groundingEvidence != null) snapshot.put("groundingEvidence", groundingEvidence);
            return objectMapper.writeValueAsString(snapshot);
        } catch (Exception e) {
            return request.title() + " " + (request.description() != null ? request.description() : "");
        }
    }
}
