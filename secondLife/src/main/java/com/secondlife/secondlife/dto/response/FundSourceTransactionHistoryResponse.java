package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.FundReconciliationStatus;

import java.time.Instant;
import java.util.UUID;

public record FundSourceTransactionHistoryResponse(
        UUID id,
        UUID fundTransactionId,
        FundReconciliationStatus oldReconciliationStatus,
        FundReconciliationStatus newReconciliationStatus,
        String action,
        String reason,
        UUID actorId,
        String actorName,
        String actorRole,
        Instant createdAt
) {
}
