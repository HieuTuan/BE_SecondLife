package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SystemWalletPendingLalamoveShipmentResponse(
        UUID shipmentId,
        UUID orderId,
        UUID inspectionOrderId,
        String leg,
        String status,
        String providerStatus,
        String lalamoveOrderCode,
        String clientOrderCode,
        String shareLink,
        String podUrl,
        BigDecimal quotedFee,
        BigDecimal actualFee,
        BigDecimal effectiveFee,
        BigDecimal userShippingCollected,
        BigDecimal feeDifference,
        List<String> linkedLalamovePaymentCodes,
        Instant deliveredAt,
        Instant createdAt
) {
}
