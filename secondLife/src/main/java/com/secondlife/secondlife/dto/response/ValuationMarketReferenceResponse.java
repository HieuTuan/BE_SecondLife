package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.ValuationPricingRegime;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Builder
public record ValuationMarketReferenceResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        UUID itemId,
        String itemName,
        String brand,
        String modelKeyword,
        String searchKeywords,
        BigDecimal newRetailPrice,
        BigDecimal usedPriceMin,
        BigDecimal usedPriceMax,
        ValuationPricingRegime pricingRegime,
        String sourceName,
        String sourceUrl,
        LocalDate referenceDate,
        String notes,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
