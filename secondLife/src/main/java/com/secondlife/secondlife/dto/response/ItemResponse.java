package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.ValuationPricingRegime;

import java.math.BigDecimal;
import java.util.UUID;

public record ItemResponse(
        UUID id,
        String name,
        UUID categoryId,
        CategoryResponse category,
        boolean selectable,
        UUID replacementForItemId,
        String variantCode,
        boolean inspectionSupported,
        boolean mandatoryHighValueInspection,
        ValuationPricingRegime pricingRegime,
        BigDecimal annualDepreciationRate
) {
    public ItemResponse(UUID id, String name, UUID categoryId, CategoryResponse category) {
        this(id, name, categoryId, category, true, null, null, true, false,
                ValuationPricingRegime.STANDARD_DEPRECIATION, null);
    }

    public ItemResponse(UUID id, String name, UUID categoryId, CategoryResponse category,
                        boolean selectable, UUID replacementForItemId, String variantCode) {
        this(id, name, categoryId, category, selectable, replacementForItemId, variantCode, true, false,
                ValuationPricingRegime.STANDARD_DEPRECIATION, null);
    }

    public ItemResponse(UUID id, String name, UUID categoryId, CategoryResponse category,
                        boolean selectable, UUID replacementForItemId, String variantCode,
                        boolean inspectionSupported, boolean mandatoryHighValueInspection) {
        this(id, name, categoryId, category, selectable, replacementForItemId, variantCode,
                inspectionSupported, mandatoryHighValueInspection,
                ValuationPricingRegime.STANDARD_DEPRECIATION, null);
    }
}
