package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.BuyerRiskLevel;

import java.time.Instant;

public record BuyerTrustStatusResponse(
        int trustScore,
        BuyerRiskLevel riskLevel,
        boolean fraudFlagged,
        boolean cooldownActive,
        Instant cooldownUntil,
        String cooldownReason,
        boolean walletPurchaseAllowed,
        long activePendingBankTransferOrders,
        int maxPendingBankTransferOrders,
        long activeUnpaidInspectionRequests,
        int maxUnpaidInspectionRequests,
        long activeUnpaidAcceptedNegotiations,
        int maxUnpaidAcceptedNegotiations,
        long recentViolationsInWindow,
        int cooldownViolationThreshold
) {}
