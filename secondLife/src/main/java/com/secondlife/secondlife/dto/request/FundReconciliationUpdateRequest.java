package com.secondlife.secondlife.dto.request;

import com.secondlife.secondlife.enums.FundReconciliationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FundReconciliationUpdateRequest(
        @NotNull(message = "Trạng thái đối soát không được để trống")
        FundReconciliationStatus reconciliationStatus,

        @Size(max = 1000)
        String reason,

        @Size(max = 2000)
        String note,

        @Size(max = 120)
        String externalBankReference
) {
}
