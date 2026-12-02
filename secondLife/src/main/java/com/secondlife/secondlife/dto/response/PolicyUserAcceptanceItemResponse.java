package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.PolicyAcceptanceContext;
import com.secondlife.secondlife.enums.PolicyAcceptanceSource;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PolicyUserAcceptanceItemResponse(
        UUID userId,
        String displayName,
        List<String> roles,
        String version,
        String acceptanceStatus,
        Instant acceptedAt,
        Instant lastConfirmedAt,
        PolicyAcceptanceSource source,
        PolicyAcceptanceContext context,
        String lastAcceptedVersion
) {}
