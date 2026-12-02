package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record TransactionFlowTraceResponse(
        String traceScope,
        UUID rootTransactionId,
        String rootTransactionCode,
        UUID orderId,
        UUID withdrawalId,
        UUID depositRequestId,
        UUID shipmentId,
        UUID lalamovePaymentId,
        BigDecimal totalActualBankInflow,
        BigDecimal totalActualBankOutflow,
        BigDecimal platformRevenueRecognized,
        String provenanceNotice,
        List<FinancialTraceEventResponse> events
) {
}
