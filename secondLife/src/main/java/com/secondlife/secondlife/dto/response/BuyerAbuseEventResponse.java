package com.secondlife.secondlife.dto.response;

import com.secondlife.secondlife.enums.BuyerAbuseEventType;

import java.time.Instant;
import java.util.UUID;

public record BuyerAbuseEventResponse(
        UUID id,
        UUID userId,
        BuyerAbuseEventType eventType,
        String referenceType,
        UUID referenceId,
        int scoreDelta,
        String note,
        UUID actorId,
        Instant createdAt
) {}
