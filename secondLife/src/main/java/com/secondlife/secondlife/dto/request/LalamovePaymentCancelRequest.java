package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.Size;

public record LalamovePaymentCancelRequest(
        @Size(max = 500, message = "Lý do hủy tối đa 500 ký tự")
        String reason
) {
}
