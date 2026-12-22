package com.secondlife.secondlife.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.secondlife.secondlife.common.ErrorResponse;
import com.secondlife.secondlife.common.ErrorResponse.FieldErrorItem;
import com.secondlife.secondlife.exception.ChatSafetyBlockedException;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/** Structured HTTP 422 response when a chat message is blocked by off-platform moderation. */
public record ChatSafetyBlockedResponse(
        boolean success,
        String message,
        String path,
        List<FieldErrorItem> errors,
        LocalDateTime timestamp,
        String code,
        Details details
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Details(
            String violationCode,
            String warningTitle,
            String warningMessage,
            int strikeCount,
            int maxStrikesBeforeMute,
            Instant mutedUntil,
            long remainingMuteSeconds,
            ChatMessageDto blockedMessage
    ) {
    }

    public static ChatSafetyBlockedResponse of(ChatSafetyBlockedException ex, String path) {
        ErrorResponse envelope = ErrorResponse.of(ex.getWarningMessage(), path);
        return new ChatSafetyBlockedResponse(
                envelope.success(),
                envelope.message(),
                envelope.path(),
                envelope.errors(),
                envelope.timestamp(),
                ex.getErrorCode(),
                new Details(
                        ex.getViolationCode().name(),
                        ex.getWarningTitle(),
                        ex.getWarningMessage(),
                        ex.getStrikeCount(),
                        ex.getMaxStrikesBeforeMute(),
                        ex.getMutedUntil(),
                        ex.getRemainingMuteSeconds(),
                        ex.getBlockedMessage()
                )
        );
    }
}
