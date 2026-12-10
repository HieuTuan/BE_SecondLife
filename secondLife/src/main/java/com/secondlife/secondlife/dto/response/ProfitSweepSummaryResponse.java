package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;

public record ProfitSweepSummaryResponse(
        BigDecimal grossPlatformRevenue,
        BigDecimal totalUnfundedExpense,
        BigDecimal estimatedNetProfit,
        BigDecimal totalProfitSwept,
        BigDecimal availableSweepableProfit,
        long recordedSweepCount
) {
}
