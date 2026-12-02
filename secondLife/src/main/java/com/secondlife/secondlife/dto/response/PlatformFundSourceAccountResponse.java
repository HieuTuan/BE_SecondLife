package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.FundSourceAccountStatus;
import com.secondlife.secondlife.enums.FundSourceAccountType;
import com.secondlife.secondlife.enums.FundSourcePurpose;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PlatformFundSourceAccountResponse(
        UUID id,
        String internalCode,
        String bankCode,
        String bankName,
        String accountHolderName,
        String accountNumberMasked,
        String accountNumber,
        FundSourceAccountType accountType,
        FundSourcePurpose purpose,
        boolean allowStaffWithdrawal,
        FundSourceAccountStatus status,
        String note,
        UUID createdBy,
        UUID updatedBy,
        Instant createdAt,
        Instant updatedAt,
        BigDecimal totalInflow,
        BigDecimal totalOutflow,
        BigDecimal netRecordedFlow,
        long transactionCount,
        long pendingReconciliationCount,
        long mismatchCount
) {
}
