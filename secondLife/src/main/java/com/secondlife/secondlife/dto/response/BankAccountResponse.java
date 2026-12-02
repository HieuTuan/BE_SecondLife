package com.secondlife.secondlife.dto.response;

import java.time.Instant;
import java.util.UUID;

public record BankAccountResponse(
        UUID id,
        String bankCode,
        String bankName,
        String accountNumber,
        String accountHolderName,
        boolean isPrimary,
        Instant updatedAt
) {}
