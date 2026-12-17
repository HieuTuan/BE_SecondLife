package com.secondlife.secondlife.dto.response;

import java.time.Instant;
import java.util.UUID;

public record BuyerAntiSpamPolicyResponse(
        UUID id,
        String policyKey,
        int maxPendingBankTransferOrders,
        int maxUnpaidInspectionRequests,
        int maxUnpaidAcceptedNegotiations,
        int rateLimitMaxActions,
        int rateLimitWindowMinutes,
        int cooldownViolationThreshold,
        int cooldownWindowHours,
        int cooldownDurationHours,
        UUID updatedBy,
        Instant updatedAt
) {}
