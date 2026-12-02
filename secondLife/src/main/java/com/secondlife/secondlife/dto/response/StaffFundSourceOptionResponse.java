package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.FundSourceAccountType;
import com.secondlife.secondlife.enums.FundSourcePurpose;

import java.util.UUID;

public record StaffFundSourceOptionResponse(
        UUID id,
        String internalCode,
        String bankCode,
        String bankName,
        String accountHolderName,
        String accountNumberMasked,
        FundSourceAccountType accountType,
        FundSourcePurpose purpose
) {
}
