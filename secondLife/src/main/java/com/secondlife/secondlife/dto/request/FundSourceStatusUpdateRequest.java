package com.secondlife.secondlife.dto.request;

import com.secondlife.secondlife.enums.FundSourceAccountStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FundSourceStatusUpdateRequest(
        @NotNull(message = "Trạng thái tài khoản nguồn không được để trống")
        FundSourceAccountStatus status,

        @Size(max = 1000)
        String reason
) {
}
