package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.PolicyAuditAction;
import com.secondlife.secondlife.enums.PolicyType;

import java.time.Instant;
import java.util.UUID;

public record PolicyVersionAuditResponse(
        UUID id,
        UUID policyVersionId,
        PolicyType policyType,
        String version,
        PolicyAuditAction action,
        UUID actorId,
        String oldMetadata,
        String newMetadata,
        String reason,
        Instant createdAt
) {}
