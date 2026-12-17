package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClearBuyerCooldownRequest(
        @NotBlank(message = "Vui lòng nhập lý do gỡ hạn chế")
        @Size(max = 500, message = "Lý do không được vượt quá 500 ký tự")
        String reason
) {}
