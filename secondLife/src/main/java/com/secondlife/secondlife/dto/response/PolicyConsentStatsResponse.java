package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;

import java.util.Map;
import java.util.UUID;

public record PolicyConsentStatsResponse(
        UUID policyVersionId,
        PolicyType policyType,
        PolicyAudience audience,
        String language,
        String version,
        PolicyVersionStatus status,
        long eligibleUserCount,
        long acceptedCount,
        long pendingCount,
        long reacceptanceNeededCount,
        double completionPercentage,
        Map<String, Long> acceptedByRole,
        Map<String, Long> acceptedBySource
) {}
