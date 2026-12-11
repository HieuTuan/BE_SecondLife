package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SystemWalletLalamoveSettlementResultResponse(
        int settledCount,
        BigDecimal totalSettledAmount,
        BigDecimal shippingBalanceBefore,
        BigDecimal shippingBalanceAfter,
        String settlementReference,
        String note,
        UUID settledBy,
        Instant settledAt,
        List<SystemWalletTransactionResponse> entries
) {
}
