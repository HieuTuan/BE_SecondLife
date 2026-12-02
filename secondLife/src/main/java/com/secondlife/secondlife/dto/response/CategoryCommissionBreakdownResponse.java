package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record CategoryCommissionBreakdownResponse(
        UUID categoryId,
        String categoryName,
        long settledOrderCount,
        BigDecimal totalGmv,
        BigDecimal totalCommission,
        BigDecimal averageCommissionRate
) {
}
