package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateDraftRequest(
    @Size(max = 255) String title,
    @Size(max = 10000) String description,
    String itemCondition,
    @DecimalMin("0") BigDecimal price,
    @Min(1) Integer shippingWeight,
    @Min(1) Integer shippingLength,
    @Min(1) Integer shippingWidth,
    @Min(1) Integer shippingHeight
) {
}
