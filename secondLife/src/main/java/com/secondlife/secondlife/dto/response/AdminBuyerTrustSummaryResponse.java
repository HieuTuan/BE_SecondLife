package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.BuyerRiskLevel;

import java.time.Instant;
import java.util.UUID;

public record AdminBuyerTrustSummaryResponse(
        UUID userId,
        String email,
        String fullName,
        int trustScore,
        BuyerRiskLevel riskLevel,
        boolean fraudFlagged,
        boolean cooldownActive,
        Instant cooldownUntil,
        String cooldownReason,
        int consecutiveViolations,
        int totalPaymentExpirations,
        int totalCompletedOrders,
        Instant lastViolationAt,
        Instant updatedAt
) {}
