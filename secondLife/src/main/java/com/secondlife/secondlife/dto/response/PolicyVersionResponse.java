package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;

import java.time.Instant;
import java.util.UUID;

public record PolicyVersionResponse(
        UUID id,
        PolicyType policyType,
        PolicyAudience audience,
        String language,
        String title,
        String version,
        String contentMarkdown,
        String contentHash,
        PolicyVersionStatus status,
        boolean requiresReacceptance,
        boolean mandatoryAcceptance,
        String changeSummary,
        Instant publishedAt,
        Instant effectiveAt,
        Instant scheduledAt,
        Instant archivedAt,
        UUID createdBy,
        UUID updatedBy,
        UUID publishedBy,
        UUID archivedBy,
        UUID scheduledBy,
        Long lockVersion,
        Instant createdAt,
        Instant updatedAt
) {
    public PolicyVersionResponse(
            UUID id,
            PolicyType policyType,
            String title,
            String version,
            String contentMarkdown,
            String contentHash,
            PolicyVersionStatus status,
            boolean requiresReacceptance,
            Instant publishedAt,
            Instant effectiveAt,
            Instant updatedAt
    ) {
        this(
                id,
                policyType,
                PolicyAudience.ALL_USERS,
                "vi",
                title,
                version,
                contentMarkdown,
                contentHash,
                status,
                requiresReacceptance,
                true,
                null,
                publishedAt,
                effectiveAt,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                0L,
                null,
                updatedAt
        );
    }
}
