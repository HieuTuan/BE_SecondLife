package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ItemRequest(
        @NotNull UUID categoryId,
        @NotBlank @Size(max = 255) String name,
        Boolean inspectionSupported,
        Boolean mandatoryHighValueInspection
) {
    public ItemRequest(UUID categoryId, String name) {
        this(categoryId, name, null, null);
    }
}
