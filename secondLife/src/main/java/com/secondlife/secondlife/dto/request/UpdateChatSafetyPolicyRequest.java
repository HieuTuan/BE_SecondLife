package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateChatSafetyPolicyRequest(
        @NotNull Boolean enabled,
        @NotNull @Min(1) @Max(20) Integer maxStrikesBeforeMute,
        @NotNull @Min(5) @Max(1440) Integer strikeWindowMinutes,
        @NotNull @Min(1) @Max(1440) Integer muteDurationMinutes,
        @NotNull Boolean splitMessageCheckEnabled,
        @NotNull @Min(1) @Max(10) Integer splitMessageHistoryCount,
        @NotNull @Min(1) @Max(60) Integer splitMessageWindowMinutes
) {
}
