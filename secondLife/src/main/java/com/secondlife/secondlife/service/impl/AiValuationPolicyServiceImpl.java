package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.UpdateAiValuationPolicyRequest;
import com.secondlife.secondlife.dto.response.AiValuationPolicyResponse;
import com.secondlife.secondlife.entity.AiValuationPolicy;
import com.secondlife.secondlife.repository.AiValuationPolicyRepository;
import com.secondlife.secondlife.repository.ValuationWebGroundingCacheRepository;
import com.secondlife.secondlife.service.AiValuationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AiValuationPolicyServiceImpl implements AiValuationPolicyService {

    private final AiValuationPolicyRepository policyRepository;
    private final ValuationWebGroundingCacheRepository webCacheRepository;

    @Override
    @Transactional(readOnly = true)
    public AiValuationPolicy getActivePolicyEntity() {
        return policyRepository.findByPolicyKey(AiValuationPolicy.DEFAULT_POLICY_KEY)
                .orElseGet(AiValuationPolicy::new);
    }

    @Override
    @Transactional(readOnly = true)
    public AiValuationPolicyResponse getPolicy() {
        return toResponse(getActivePolicyEntity());
    }

    @Override
    @Transactional
    public AiValuationPolicyResponse updatePolicy(UUID adminId, UpdateAiValuationPolicyRequest request) {
        AiValuationPolicy policy = policyRepository.findByPolicyKey(AiValuationPolicy.DEFAULT_POLICY_KEY)
                .orElseGet(() -> {
                    AiValuationPolicy fresh = new AiValuationPolicy();
                    fresh.setId(UUID.randomUUID());
                    fresh.setPolicyKey(AiValuationPolicy.DEFAULT_POLICY_KEY);
                    return fresh;
                });

        policy.setMinComparableSamples(request.minComparableSamples());
        policy.setComparableLookbackDays(request.comparableLookbackDays());
        policy.setGoogleSearchGroundingEnabled(Boolean.TRUE.equals(request.googleSearchGroundingEnabled()));
        policy.setGoogleSearchCacheTtlHours(request.googleSearchCacheTtlHours());
        policy.setGoogleSearchDailyLimit(request.googleSearchDailyLimit());
        policy.setGoogleSearchTimeoutMs(request.googleSearchTimeoutMs());
        policy.setAbstainWhenInsufficientEvidence(Boolean.TRUE.equals(request.abstainWhenInsufficientEvidence()));
        policy.setMaxGuardrailDeviationPercent(request.maxGuardrailDeviationPercent());
        policy.setDefaultAnnualDepreciationRate(request.defaultAnnualDepreciationRate());
        policy.setUpdatedBy(adminId);
        policy.setUpdatedAt(Instant.now());

        AiValuationPolicy saved = policyRepository.save(policy);
        return toResponse(saved);
    }

    private AiValuationPolicyResponse toResponse(AiValuationPolicy policy) {
        long usedToday = webCacheRepository.countByFetchedAtAfter(Instant.now().minus(24, ChronoUnit.HOURS));
        return AiValuationPolicyResponse.builder()
                .id(policy.getId())
                .policyKey(policy.getPolicyKey())
                .minComparableSamples(policy.getMinComparableSamples())
                .comparableLookbackDays(policy.getComparableLookbackDays())
                .googleSearchGroundingEnabled(policy.isGoogleSearchGroundingEnabled())
                .googleSearchCacheTtlHours(policy.getGoogleSearchCacheTtlHours())
                .googleSearchDailyLimit(policy.getGoogleSearchDailyLimit())
                .googleSearchUsedToday(usedToday)
                .googleSearchTimeoutMs(policy.getGoogleSearchTimeoutMs())
                .abstainWhenInsufficientEvidence(policy.isAbstainWhenInsufficientEvidence())
                .maxGuardrailDeviationPercent(policy.getMaxGuardrailDeviationPercent())
                .defaultAnnualDepreciationRate(policy.getDefaultAnnualDepreciationRate())
                .updatedBy(policy.getUpdatedBy())
                .updatedAt(policy.getUpdatedAt())
                .build();
    }
}
