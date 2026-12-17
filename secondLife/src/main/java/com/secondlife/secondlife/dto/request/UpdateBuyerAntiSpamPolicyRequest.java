package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record UpdateBuyerAntiSpamPolicyRequest(
        @Min(1) @Max(20) int maxPendingBankTransferOrders,
        @Min(1) @Max(20) int maxUnpaidInspectionRequests,
        @Min(1) @Max(20) int maxUnpaidAcceptedNegotiations,
        @Min(1) @Max(100) int rateLimitMaxActions,
        @Min(1) @Max(120) int rateLimitWindowMinutes,
        @Min(1) @Max(20) int cooldownViolationThreshold,
        @Min(1) @Max(168) int cooldownWindowHours,
        @Min(1) @Max(168) int cooldownDurationHours
) {}
