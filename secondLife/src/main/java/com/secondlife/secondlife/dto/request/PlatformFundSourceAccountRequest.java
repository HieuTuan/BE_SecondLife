package com.secondlife.secondlife.dto.request;

import com.secondlife.secondlife.enums.FundSourceAccountType;
import com.secondlife.secondlife.enums.FundSourcePurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PlatformFundSourceAccountRequest(
        @NotBlank(message = "Mã định danh nội bộ không được để trống")
        @Size(max = 40)
        String internalCode,

        @NotBlank(message = "Mã ngân hàng không được để trống")
        @Size(max = 30)
        String bankCode,

        @NotBlank(message = "Tên ngân hàng không được để trống")
        @Size(max = 120)
        String bankName,

        @NotBlank(message = "Tên chủ tài khoản không được để trống")
        @Size(max = 150)
        String accountHolderName,

        @NotBlank(message = "Số tài khoản không được để trống")
        @Size(max = 50)
        String accountNumber,

        @NotNull(message = "Loại tài khoản nguồn không được để trống")
        FundSourceAccountType accountType,

        @NotNull(message = "Mục đích sử dụng không được để trống")
        FundSourcePurpose purpose,

        boolean allowStaffWithdrawal,

        @Size(max = 2000)
        String note,

        @Size(max = 1000)
        String reason
) {
}
