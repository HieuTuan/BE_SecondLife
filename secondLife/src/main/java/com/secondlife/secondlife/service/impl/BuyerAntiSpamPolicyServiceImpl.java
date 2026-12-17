package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.UpdateBuyerAntiSpamPolicyRequest;
import com.secondlife.secondlife.dto.response.BuyerAntiSpamPolicyResponse;
import com.secondlife.secondlife.entity.BuyerAntiSpamPolicy;
import com.secondlife.secondlife.mapper.BuyerAntiSpamMapper;
import com.secondlife.secondlife.repository.BuyerAntiSpamPolicyRepository;
import com.secondlife.secondlife.service.BuyerAntiSpamPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BuyerAntiSpamPolicyServiceImpl implements BuyerAntiSpamPolicyService {

    private final BuyerAntiSpamPolicyRepository policyRepository;
    private final BuyerAntiSpamMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public BuyerAntiSpamPolicy getActivePolicy() {
        return policyRepository.findByPolicyKey(BuyerAntiSpamPolicy.DEFAULT_KEY)
                .orElseGet(BuyerAntiSpamPolicy::new);
    }

    @Override
    @Transactional(readOnly = true)
    public BuyerAntiSpamPolicyResponse getPolicyResponse() {
        return mapper.toPolicyResponse(getActivePolicy());
    }

    @Override
    @Transactional
    public BuyerAntiSpamPolicyResponse updatePolicy(UUID adminId, UpdateBuyerAntiSpamPolicyRequest request) {
        BuyerAntiSpamPolicy policy = policyRepository.findByPolicyKey(BuyerAntiSpamPolicy.DEFAULT_KEY)
                .orElseGet(() -> {
                    BuyerAntiSpamPolicy created = new BuyerAntiSpamPolicy();
                    created.setPolicyKey(BuyerAntiSpamPolicy.DEFAULT_KEY);
                    return created;
                });

        policy.setMaxPendingBankTransferOrders(request.maxPendingBankTransferOrders());
        policy.setMaxUnpaidInspectionRequests(request.maxUnpaidInspectionRequests());
        policy.setMaxUnpaidAcceptedNegotiations(request.maxUnpaidAcceptedNegotiations());
        policy.setRateLimitMaxActions(request.rateLimitMaxActions());
        policy.setRateLimitWindowMinutes(request.rateLimitWindowMinutes());
        policy.setCooldownViolationThreshold(request.cooldownViolationThreshold());
        policy.setCooldownWindowHours(request.cooldownWindowHours());
        policy.setCooldownDurationHours(request.cooldownDurationHours());
        policy.setUpdatedBy(adminId);
        policy.setUpdatedAt(Instant.now());

        return mapper.toPolicyResponse(policyRepository.save(policy));
    }
}
