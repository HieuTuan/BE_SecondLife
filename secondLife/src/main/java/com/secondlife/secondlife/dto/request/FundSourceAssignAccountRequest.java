package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record FundSourceAssignAccountRequest(
        @NotNull(message = "Vui lòng chọn tài khoản nguồn SecondLife")
        UUID sourceAccountId,

        @NotBlank(message = "Vui lòng nhập lý do gán tài khoản nguồn")
        @Size(min = 3, max = 500, message = "Lý do cần từ 3 đến 500 ký tự")
        String reason,

        @Size(max = 120, message = "Mã tham chiếu ngân hàng tối đa 120 ký tự")
        String externalBankReference
) {
}
