package com.secondlife.secondlife.dto.request;

import com.secondlife.secondlife.enums.PolicyAudience;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record UpdatePolicyDraftRequest(
        @Size(max = 255, message = "Policy title must not exceed 255 characters")
        String title,

        @Size(max = 50, message = "Policy version must not exceed 50 characters")
        String version,

        PolicyAudience audience,

        @Size(max = 10, message = "Language must not exceed 10 characters")
        String language,

        String contentMarkdown,

        Instant effectiveAt,

        Boolean requiresReacceptance,

        Boolean mandatoryAcceptance,

        String changeSummary,

        @Schema(description = "Optional optimistic locking version")
        Long lockVersion
) {}
