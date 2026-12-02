package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.LalamovePaymentModel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LalamovePaymentResponse(
        UUID id,
        String paymentCode,
        LalamovePaymentModel paymentModel,
        String providerName,
        String providerAccountLabel,
        UUID sourceAccountId,
        String sourceAccountCode,
        String sourceBankName,
        String sourceAccountNumberMasked,
        String sourceAccountHolder,
        BigDecimal amount,
        BigDecimal allocatedAmount,
        BigDecimal unallocatedAmount,
        String currency,
        String externalBankReference,
        String invoiceNumber,
        Instant paymentDate,
        String evidenceUrl,
        String note,
        UUID fundSourceTransactionId,
        String status,
        FundReconciliationStatus reconciliationStatus,
        UUID recordedBy,
        String recordedByName,
        Instant createdAt,
        List<LalamovePaymentAllocationResponse> allocations
) {
}
