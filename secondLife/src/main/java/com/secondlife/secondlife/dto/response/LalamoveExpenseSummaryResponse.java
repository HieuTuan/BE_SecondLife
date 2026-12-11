package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;

public record LalamoveExpenseSummaryResponse(
        BigDecimal totalRecordedShippingExpense,
        BigDecimal totalActualLalamovePaid,
        BigDecimal totalAllocatedToShipments,
        BigDecimal totalUnpaidShippingExpense,
        BigDecimal unallocatedPrepaidAmount,
        long pendingReconciliationCount,
        String paymentModelNote
) {
}
