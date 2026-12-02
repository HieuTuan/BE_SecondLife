package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LalamovePaymentAllocationResponse(
        UUID id,
        UUID lalamovePaymentId,
        UUID shipmentId,
        UUID orderId,
        String shipmentOrderCode,
        String shipmentClientOrderCode,
        BigDecimal allocatedAmount,
        String note,
        UUID createdBy,
        Instant createdAt
) {
}
