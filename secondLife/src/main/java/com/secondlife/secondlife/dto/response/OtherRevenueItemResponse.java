package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OtherRevenueItemResponse(
        UUID id,
        String revenueType,
        String title,
        String description,
        UUID userId,
        String userName,
        BigDecimal amount,
        String currency,
        String status,
        Instant occurredAt
) {
}
