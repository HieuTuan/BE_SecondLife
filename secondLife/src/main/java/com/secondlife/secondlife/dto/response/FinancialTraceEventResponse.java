package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.FinancialTraceLayer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record FinancialTraceEventResponse(
        int sequence,
        Instant timestamp,
        FinancialTraceLayer layer,
        String eventType,
        String title,
        String description,
        BigDecimal amount,
        String currency,
        String direction,
        String sourceAccountLabel,
        String destinationAccountLabel,
        String referenceType,
        UUID referenceId,
        String referenceCode,
        String externalBankReference,
        UUID actorId,
        String actorName,
        String actorRole,
        String status,
        String evidenceUrl
) {
}
