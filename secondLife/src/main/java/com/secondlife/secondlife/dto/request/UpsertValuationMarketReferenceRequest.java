package com.secondlife.secondlife.dto.request;

import com.secondlife.secondlife.enums.ValuationPricingRegime;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record UpsertValuationMarketReferenceRequest(
        UUID categoryId,
        UUID itemId,
        @Size(max = 120) String brand,
        @NotBlank @Size(max = 200) String modelKeyword,
        @Size(max = 1000) String searchKeywords,
        @DecimalMin("1000") BigDecimal newRetailPrice,
        @NotNull @DecimalMin("1000") BigDecimal usedPriceMin,
        @NotNull @DecimalMin("1000") BigDecimal usedPriceMax,
        @NotNull ValuationPricingRegime pricingRegime,
        @NotBlank @Size(max = 160) String sourceName,
        @Size(max = 1000) String sourceUrl,
        LocalDate referenceDate,
        @Size(max = 2000) String notes,
        Boolean active
) {
}
