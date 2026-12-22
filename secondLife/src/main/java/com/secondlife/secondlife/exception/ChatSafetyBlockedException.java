package com.secondlife.secondlife.exception;

import com.secondlife.secondlife.dto.response.ChatMessageDto;
import com.secondlife.secondlife.enums.ChatSafetyViolationCode;
import lombok.Getter;

import java.time.Instant;

@Getter
public class ChatSafetyBlockedException extends RuntimeException {

    private final String errorCode;
    private final ChatSafetyViolationCode violationCode;
    private final String warningTitle;
    private final String warningMessage;
    private final int strikeCount;
    private final int maxStrikesBeforeMute;
    private final Instant mutedUntil;
    private final long remainingMuteSeconds;
    private final ChatMessageDto blockedMessage;

    public ChatSafetyBlockedException(
            String errorCode,
            ChatSafetyViolationCode violationCode,
            String warningTitle,
            String warningMessage,
            int strikeCount,
            int maxStrikesBeforeMute,
            Instant mutedUntil,
            long remainingMuteSeconds) {
        this(errorCode, violationCode, warningTitle, warningMessage,
                strikeCount, maxStrikesBeforeMute, mutedUntil, remainingMuteSeconds, null);
    }

    public ChatSafetyBlockedException(
            String errorCode,
            ChatSafetyViolationCode violationCode,
            String warningTitle,
            String warningMessage,
            int strikeCount,
            int maxStrikesBeforeMute,
            Instant mutedUntil,
            long remainingMuteSeconds,
            ChatMessageDto blockedMessage) {
        super(warningMessage);
        this.errorCode = errorCode;
        this.violationCode = violationCode;
        this.warningTitle = warningTitle;
        this.warningMessage = warningMessage;
        this.strikeCount = strikeCount;
        this.maxStrikesBeforeMute = maxStrikesBeforeMute;
        this.mutedUntil = mutedUntil;
        this.remainingMuteSeconds = Math.max(0L, remainingMuteSeconds);
        this.blockedMessage = blockedMessage;
    }
}
