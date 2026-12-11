package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderCommissionItemResponse(
        UUID settlementId,
        UUID orderId,
        UUID postId,
        String postTitle,
        UUID categoryId,
        String categoryName,
        UUID buyerId,
        String buyerName,
        UUID sellerId,
        String sellerName,
        BigDecimal orderFinalPrice,
        BigDecimal commissionBase,
        BigDecimal commissionRate,
        BigDecimal rawCommission,
        BigDecimal platformCommission,
        BigDecimal sellerPayout,
        BigDecimal shippingFee,
        UUID ruleId,
        String ruleName,
        String ruleType,
        String currency,
        Instant settledAt
) {
}
