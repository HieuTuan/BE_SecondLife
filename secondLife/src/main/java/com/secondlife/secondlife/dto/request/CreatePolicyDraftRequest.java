package com.secondlife.secondlife.dto.request;

import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record CreatePolicyDraftRequest(
        @Schema(description = "Policy type (defaults to TERMS_OF_SERVICE, or inherited when cloning)")
        PolicyType policyType,

        @Schema(description = "Target audience (defaults to ALL_USERS, or inherited when cloning)")
        PolicyAudience audience,

        @Size(max = 10, message = "Language must not exceed 10 characters")
        @Schema(description = "Policy language (defaults to vi)", example = "vi")
        String language,

        @Size(max = 255, message = "Policy title must not exceed 255 characters")
        String title,

        @Size(max = 50, message = "Policy version must not exceed 50 characters")
        @Schema(description = "Optional semantic version; auto-suggested if blank", example = "1.1.0")
        String version,

        String contentMarkdown,

        @Schema(description = "Optional target effective timestamp")
        Instant effectiveAt,

        @Schema(description = "Whether existing users must re-accept this version (defaults to true)")
        Boolean requiresReacceptance,

        @Schema(description = "Whether acceptance is mandatory for eligible users (defaults to true)")
        Boolean mandatoryAcceptance,

        @Schema(description = "Summary of changes in this version")
        String changeSummary,

        @Schema(description = "Optional source policy version ID to clone from")
        UUID cloneFromVersionId
) {}
