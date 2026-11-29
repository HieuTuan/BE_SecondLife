package com.secondlife.secondlife.dto.response;

import java.util.List;

public record PendingPoliciesResponse(
        boolean hasPendingMandatory,
        int totalPendingCount,
        int mandatoryPendingCount,
        List<PolicyAcceptanceStatusResponse> pendingPolicies
) {}
