package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record SellerCommissionBreakdownResponse(
        UUID sellerId,
        String sellerName,
        String sellerEmail,
        long settledOrderCount,
        BigDecimal totalGmv,
        BigDecimal totalCommission,
        BigDecimal totalSellerPayout
) {
}
