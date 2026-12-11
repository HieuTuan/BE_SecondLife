package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record RevenueCommissionSummaryResponse(
        BigDecimal totalOrderCommission,
        BigDecimal totalInspectionRetainedFee,
        BigDecimal totalPackageRevenue,
        BigDecimal totalCreditPurchaseRevenue,
        BigDecimal totalPlatformRevenue,
        BigDecimal totalSettledGmv,
        long settledOrderCount,
        BigDecimal averageCommissionRate,
        List<DailyRevenuePointResponse> dailyTrend,
        List<CategoryCommissionBreakdownResponse> categoryBreakdown,
        List<SellerCommissionBreakdownResponse> topSellers
) {
}
