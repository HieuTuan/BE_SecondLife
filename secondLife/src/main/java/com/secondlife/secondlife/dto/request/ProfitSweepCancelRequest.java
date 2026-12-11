package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProfitSweepCancelRequest(
        @NotBlank(message = "Vui lòng nhập lý do hủy phiếu kết chuyển")
        @Size(min = 3, max = 500, message = "Lý do hủy cần từ 3 đến 500 ký tự")
        String reason
) {
}
