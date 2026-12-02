package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.FundSourceAccountStatus;

import java.time.Instant;
import java.util.UUID;

public record PlatformFundSourceAccountAuditResponse(
        UUID id,
        UUID sourceAccountId,
        String action,
        FundSourceAccountStatus oldStatus,
        FundSourceAccountStatus newStatus,
        String changeSummary,
        String reason,
        UUID actorId,
        String actorName,
        Instant createdAt
) {
}
