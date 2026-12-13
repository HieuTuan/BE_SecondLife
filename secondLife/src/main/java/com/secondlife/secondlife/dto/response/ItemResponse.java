package com.secondlife.secondlife.dto.response;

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
        boolean mandatoryHighValueInspection
) {
    public ItemResponse(UUID id, String name, UUID categoryId, CategoryResponse category) {
        this(id, name, categoryId, category, true, null, null, true, false);
    }

    public ItemResponse(UUID id, String name, UUID categoryId, CategoryResponse category,
                        boolean selectable, UUID replacementForItemId, String variantCode) {
        this(id, name, categoryId, category, selectable, replacementForItemId, variantCode, true, false);
    }
}
