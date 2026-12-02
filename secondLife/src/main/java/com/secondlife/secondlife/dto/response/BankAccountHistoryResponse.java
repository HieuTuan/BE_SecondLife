package com.secondlife.secondlife.dto.response;

import java.time.Instant;
import java.util.UUID;

public record BankAccountHistoryResponse(
        UUID id,
        UUID bankAccountId,
        String action,
        String previousBankCode,
        String previousBankName,
        String previousAccountNumber,
        String previousAccountHolderName,
        String bankCode,
        String bankName,
        String accountNumber,
        String accountHolderName,
        Instant createdAt
) {}
