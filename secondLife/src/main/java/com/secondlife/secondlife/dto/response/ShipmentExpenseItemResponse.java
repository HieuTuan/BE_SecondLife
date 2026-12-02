package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ShipmentExpenseItemResponse(
        UUID shipmentId,
        UUID orderId,
        UUID inspectionOrderId,
        String provider,
        String leg,
        String status,
        String providerStatus,
        String orderCode,
        String clientOrderCode,
        BigDecimal quotedFee,
        BigDecimal actualFee,
        BigDecimal effectiveFee,
        BigDecimal allocatedPaidAmount,
        BigDecimal unpaidAmount,
        String paymentState,
        List<String> linkedPaymentCodes,
        Instant deliveredAt,
        Instant createdAt
) {
}
