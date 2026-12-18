package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.request.UpdateAiValuationPolicyRequest;
import com.secondlife.secondlife.dto.response.AiValuationPolicyResponse;
import com.secondlife.secondlife.entity.AiValuationPolicy;

import java.util.UUID;

public interface AiValuationPolicyService {
    AiValuationPolicy getActivePolicyEntity();

    AiValuationPolicyResponse getPolicy();

    AiValuationPolicyResponse updatePolicy(UUID adminId, UpdateAiValuationPolicyRequest request);
}
