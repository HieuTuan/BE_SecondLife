package com.secondlife.secondlife.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BulkImportValuationReferencesRequest(
        @NotEmpty @Size(max = 200) List<@Valid UpsertValuationMarketReferenceRequest> references
) {
}
