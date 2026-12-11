package com.secondlife.secondlife.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record LalamovePaymentAllocateRequest(
        @NotEmpty(message = "Danh sách phân bổ không được để trống")
        @Valid
        List<LalamoveAllocationItemRequest> allocations
) {
}
