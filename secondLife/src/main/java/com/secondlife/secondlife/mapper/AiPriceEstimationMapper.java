package com.secondlife.secondlife.mapper;

import com.secondlife.secondlife.config.MapStructConfiguration;
import com.secondlife.secondlife.dto.response.AiDirectPriceEstimateResponse;
import com.secondlife.secondlife.dto.response.AiPriceEstimationResponse;
import com.secondlife.secondlife.dto.response.ValuationEvidenceItemResponse;
import com.secondlife.secondlife.entity.AiPriceEstimate;
import com.secondlife.secondlife.integration.ai.AiPriceProvider;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Component
public class AiPriceEstimationMapper {
    private static final TypeReference<List<ValuationEvidenceItemResponse>> EVIDENCE_LIST_TYPE =
            new TypeReference<>() {};

    private final Delegate delegate;
    private ObjectMapper objectMapper;

    public AiPriceEstimationMapper(Delegate delegate) {
        this.delegate = delegate;
    }

    @Autowired(required = false)
    public void setObjectMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public AiDirectPriceEstimateResponse toResponse(AiPriceProvider.PriceSuggestion suggestion) {
        return delegate.toResponse(suggestion);
    }

    public AiPriceEstimationResponse toEstimateResponse(AiPriceEstimate estimate) {
        if (estimate == null) {
            return null;
        }
        return AiPriceEstimationResponse.builder()
                .estimateId(estimate.getId())
                .requestId(estimate.getRequestId() == null ? null : estimate.getRequestId().toString())
                .fairPriceMin(estimate.getFairPriceMin())
                .fairPriceMax(estimate.getFairPriceMax())
                .suggestedPrice(estimate.getSuggestedPrice())
                .modelVersion(estimate.getModelVersion())
                .expectedSellTime(estimate.getExpectedSellTime())
                .createdAt(estimate.getCreatedAt())
                .confidenceLevel(estimate.getConfidenceLevel())
                .confidenceScore(estimate.getConfidenceScore())
                .pricingRegime(estimate.getPricingRegime())
                .abstained(estimate.isAbstained())
                .guardrailApplied(estimate.isGuardrailApplied())
                .guardrailNote(estimate.getGuardrailNote())
                .evidenceSummary(estimate.getEvidenceSummary())
                .comparableCount(estimate.getComparableCount())
                .benchmarkCount(estimate.getBenchmarkCount())
                .webSourceCount(estimate.getWebSourceCount())
                .evidences(parseEvidences(estimate.getEvidenceJson()))
                .build();
    }

    public List<ValuationEvidenceItemResponse> parseEvidences(String evidenceJson) {
        if (evidenceJson == null || evidenceJson.isBlank()) {
            return List.of();
        }
        try {
            ObjectMapper om = this.objectMapper != null ? this.objectMapper : new ObjectMapper();
            List<ValuationEvidenceItemResponse> list = om.readValue(evidenceJson, EVIDENCE_LIST_TYPE);
            return list == null ? List.of() : list;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    @Mapper(config = MapStructConfiguration.class)
    public interface Delegate {
        @Mapping(target = "fairPriceMin", source = "min")
        @Mapping(target = "fairPriceMax", source = "max")
        @Mapping(target = "suggestedPrice", source = "suggested")
        @Mapping(target = "confidenceLevel", ignore = true)
        @Mapping(target = "confidenceScore", ignore = true)
        @Mapping(target = "pricingRegime", ignore = true)
        @Mapping(target = "abstained", constant = "false")
        @Mapping(target = "guardrailApplied", constant = "false")
        @Mapping(target = "guardrailNote", ignore = true)
        @Mapping(target = "evidenceSummary", ignore = true)
        @Mapping(target = "comparableCount", constant = "0")
        @Mapping(target = "benchmarkCount", constant = "0")
        @Mapping(target = "webSourceCount", constant = "0")
        @Mapping(target = "evidences", expression = "java(java.util.List.of())")
        AiDirectPriceEstimateResponse toResponse(AiPriceProvider.PriceSuggestion suggestion);
    }
}
