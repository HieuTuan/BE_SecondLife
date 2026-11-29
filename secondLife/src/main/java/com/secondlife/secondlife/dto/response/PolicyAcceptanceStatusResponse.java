package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;

import java.time.Instant;
import java.util.UUID;

public record PolicyAcceptanceStatusResponse(
        PolicyType policyType,
        PolicyAudience audience,
        String language,
        UUID activePolicyVersionId,
        String activeVersion,
        String activeTitle,
        String changeSummary,
        boolean mandatoryAcceptance,
        boolean requiresReacceptance,
        Instant publishedAt,
        Instant effectiveAt,
        boolean requiresAcceptance,
        boolean acceptedCurrentVersion,
        Instant acceptedAt,
        Instant lastConfirmedAt,
        String lastAcceptedVersion,
        Instant lastAcceptedAt
) {
    public PolicyAcceptanceStatusResponse(
            PolicyType policyType,
            UUID activePolicyVersionId,
            String activeVersion,
            String activeTitle,
            Instant publishedAt,
            Instant effectiveAt,
            boolean requiresAcceptance,
            boolean acceptedCurrentVersion,
            Instant acceptedAt,
            Instant lastConfirmedAt,
            String lastAcceptedVersion,
            Instant lastAcceptedAt
    ) {
        this(
                policyType,
                PolicyAudience.ALL_USERS,
                "vi",
                activePolicyVersionId,
                activeVersion,
                activeTitle,
                null,
                true,
                true,
                publishedAt,
                effectiveAt,
                requiresAcceptance,
                acceptedCurrentVersion,
                acceptedAt,
                lastConfirmedAt,
                lastAcceptedVersion,
                lastAcceptedAt
        );
    }
}
