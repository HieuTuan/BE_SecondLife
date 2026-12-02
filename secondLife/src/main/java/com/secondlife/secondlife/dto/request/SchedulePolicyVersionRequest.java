package com.secondlife.secondlife.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record SchedulePolicyVersionRequest(
        @NotNull(message = "Effective timestamp is required for scheduling")
        @Schema(description = "Future timestamp when the policy will automatically become ACTIVE")
        Instant effectiveAt,

        @Schema(description = "Optional audit reason for scheduling")
        String reason
) {}
