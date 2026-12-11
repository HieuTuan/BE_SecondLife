package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record LalamoveAllocationItemRequest(
        @NotNull(message = "Mã vận đơn (shipmentId) không được để trống")
        UUID shipmentId,
        @NotNull(message = "Số tiền phân bổ không được để trống")
        @DecimalMin(value = "0.01", message = "Số tiền phân bổ phải lớn hơn 0")
        BigDecimal allocatedAmount,
        @Size(max = 500, message = "Ghi chú phân bổ tối đa 500 ký tự")
        String note
) {
}
