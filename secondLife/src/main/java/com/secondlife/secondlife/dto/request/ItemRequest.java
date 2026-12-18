package com.secondlife.secondlife.dto.request;

import com.secondlife.secondlife.enums.ValuationPricingRegime;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record ItemRequest(
        @NotNull UUID categoryId,
        @NotBlank @Size(max = 255) String name,
        Boolean inspectionSupported,
        Boolean mandatoryHighValueInspection,
        ValuationPricingRegime pricingRegime,
        @DecimalMin("0.0000") @DecimalMax("0.9000") BigDecimal annualDepreciationRate
) {
    public ItemRequest(UUID categoryId, String name) {
        this(categoryId, name, null, null, null, null);
    }

    public ItemRequest(UUID categoryId, String name, Boolean inspectionSupported, Boolean mandatoryHighValueInspection) {
        this(categoryId, name, inspectionSupported, mandatoryHighValueInspection, null, null);
    }
}
