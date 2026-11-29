package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;

import java.time.Instant;
import java.util.UUID;

public record PolicyVersionSummaryResponse(
        UUID id,
        PolicyType policyType,
        PolicyAudience audience,
        String language,
        String title,
        String version,
        String contentHash,
        PolicyVersionStatus status,
        boolean requiresReacceptance,
        boolean mandatoryAcceptance,
        String changeSummary,
        Instant publishedAt,
        Instant effectiveAt,
        Instant scheduledAt,
        Instant archivedAt,
        Long lockVersion,
        Instant createdAt,
        Instant updatedAt
) {
    public PolicyVersionSummaryResponse(
            UUID id,
            PolicyType policyType,
            String title,
            String version,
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
                contentHash,
                status,
                requiresReacceptance,
                true,
                null,
                publishedAt,
                effectiveAt,
                null,
                null,
                0L,
                null,
                updatedAt
        );
    }
}
