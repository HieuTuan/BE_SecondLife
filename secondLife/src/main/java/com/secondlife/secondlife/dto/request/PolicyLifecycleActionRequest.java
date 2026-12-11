package com.secondlife.secondlife.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record PolicyLifecycleActionRequest(
        @Schema(description = "Optional effective timestamp for publish action")
        Instant effectiveAt,

        @Schema(description = "Optional reason recorded in immutable audit log")
        String reason
) {}
