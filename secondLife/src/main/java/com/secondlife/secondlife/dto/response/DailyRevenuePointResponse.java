package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;

public record DailyRevenuePointResponse(
        String date,
        BigDecimal orderCommission,
        BigDecimal inspectionRetainedFee,
        BigDecimal packageRevenue,
        BigDecimal creditPurchaseRevenue,
        BigDecimal totalRevenue,
        long settledOrderCount
) {
}
