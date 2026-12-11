package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProfitSweepResponse(
        UUID id,
        String sweepCode,
        UUID fromSourceAccountId,
        String fromSourceAccountCode,
        String fromSourceBankName,
        String fromSourceAccountNumberMasked,
        UUID toSourceAccountId,
        String toSourceAccountCode,
        String toSourceBankName,
        String toSourceAccountNumberMasked,
        BigDecimal amount,
        String currency,
        String bankTransactionRef,
        String evidenceUrl,
        String note,
        String status,
        UUID outflowTransactionId,
        UUID inflowTransactionId,
        Instant sweptAt,
        UUID createdBy,
        String createdByName,
        UUID cancelledBy,
        String cancelledByName,
        Instant cancelledAt,
        String cancelReason,
        Instant createdAt
) {
}
