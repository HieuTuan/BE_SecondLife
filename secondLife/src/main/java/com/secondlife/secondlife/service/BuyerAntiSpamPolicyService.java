package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.request.UpdateBuyerAntiSpamPolicyRequest;
import com.secondlife.secondlife.dto.response.BuyerAntiSpamPolicyResponse;
import com.secondlife.secondlife.entity.BuyerAntiSpamPolicy;

import java.util.UUID;

public interface BuyerAntiSpamPolicyService {

    BuyerAntiSpamPolicy getActivePolicy();

    BuyerAntiSpamPolicyResponse getPolicyResponse();

    BuyerAntiSpamPolicyResponse updatePolicy(UUID adminId, UpdateBuyerAntiSpamPolicyRequest request);
}
