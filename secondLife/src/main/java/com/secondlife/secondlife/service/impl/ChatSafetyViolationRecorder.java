package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.response.ChatMessageDto;
import com.secondlife.secondlife.entity.ChatMessage;
import com.secondlife.secondlife.entity.ChatRoom;
import com.secondlife.secondlife.entity.ChatSafetyPolicy;
import com.secondlife.secondlife.entity.ChatSafetyViolation;
import com.secondlife.secondlife.entity.ChatUserSafetyState;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.ChatMessageDeliveryStatus;
import com.secondlife.secondlife.enums.ChatSafetyViolationCode;
import com.secondlife.secondlife.mapper.ChatMapper;
import com.secondlife.secondlife.repository.ChatMessageRepository;
import com.secondlife.secondlife.repository.ChatRoomRepository;
import com.secondlife.secondlife.repository.ChatSafetyViolationRepository;
import com.secondlife.secondlife.repository.ChatUserSafetyStateRepository;
import com.secondlife.secondlife.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Persists blocked chat safety violations, rolling strike/mute states, and a sender-only BLOCKED
 * chat message in an independent REQUIRES_NEW transaction so throwing HTTP 422 never rolls them back.
 */
@Component
@RequiredArgsConstructor
class ChatSafetyViolationRecorder {

    private static final int MAX_EXCERPT_LENGTH = 500;

    private final ChatSafetyViolationRepository violationRepository;
    private final ChatUserSafetyStateRepository stateRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final UserRepository userRepository;
    private final ChatMapper chatMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public RecordedPenalty recordViolation(
            UUID roomId,
            UUID postId,
            UUID senderId,
            String originalContent,
            ChatOffPlatformDetector.DetectionMatch match,
            ChatSafetyPolicy policy) {
        Instant now = Instant.now();
        int maxStrikes = Math.max(1, policy.getMaxStrikesBeforeMute());
        int strikeWindowMinutes = Math.max(5, policy.getStrikeWindowMinutes());
        int muteDurationMinutes = Math.max(1, policy.getMuteDurationMinutes());

        ChatUserSafetyState state = stateRepository.findById(senderId).orElseGet(() -> {
            ChatUserSafetyState fresh = new ChatUserSafetyState();
            fresh.setUserId(senderId);
            return fresh;
        });

        Instant windowStart = state.getWindowStartedAt();
        if (windowStart == null || windowStart.plus(strikeWindowMinutes, ChronoUnit.MINUTES).isBefore(now)) {
            state.setWindowStartedAt(now);
            state.setRecentViolationCount(0);
        }

        int nextStrike = state.getRecentViolationCount() + 1;
        state.setRecentViolationCount(nextStrike);
        state.setTotalViolations(state.getTotalViolations() + 1);
        state.setLastViolationAt(now);
        state.setLastViolationCode(match.violationCode().name());
        state.setUpdatedAt(now);

        Instant mutedUntil = state.getMutedUntil();
        if (nextStrike >= maxStrikes) {
            Instant newMute = now.plus(muteDurationMinutes, ChronoUnit.MINUTES);
            if (mutedUntil == null || newMute.isAfter(mutedUntil)) {
                mutedUntil = newMute;
            }
            state.setMutedUntil(mutedUntil);
        }

        stateRepository.save(state);

        Instant activeMutedUntil = (mutedUntil != null && mutedUntil.isAfter(now)) ? mutedUntil : null;
        long remainingSeconds = activeMutedUntil != null
                ? Math.max(1L, ChronoUnit.SECONDS.between(now, activeMutedUntil))
                : 0L;
        String warningMessage = buildBlockWarningMessage(
                match.violationCode(), nextStrike, maxStrikes, activeMutedUntil != null, muteDurationMinutes);

        ChatSafetyViolation violation = new ChatSafetyViolation();
        violation.setRoomId(roomId);
        violation.setPostId(postId);
        violation.setSenderId(senderId);
        violation.setViolationCode(match.violationCode().name());
        violation.setRuleLabel(truncate(match.ruleLabel(), 160));
        violation.setOriginalExcerpt(truncate(originalContent, MAX_EXCERPT_LENGTH));
        violation.setNormalizedExcerpt(truncate(match.normalizedExcerpt(), MAX_EXCERPT_LENGTH));
        violation.setDetectedPattern(truncate(match.detectedPattern(), 200));
        violation.setStrikeNumber(nextStrike);
        violation.setMutedUntil(activeMutedUntil);
        violation.setCreatedAt(now);
        violationRepository.save(violation);

        ChatMessageDto blockedMessage = persistSenderOnlyBlockedMessage(
                roomId, senderId, originalContent, match.violationCode(), warningMessage, now);

        return new RecordedPenalty(
                nextStrike, maxStrikes, activeMutedUntil, remainingSeconds, warningMessage, blockedMessage);
    }

    private ChatMessageDto persistSenderOnlyBlockedMessage(
            UUID roomId,
            UUID senderId,
            String originalContent,
            ChatSafetyViolationCode violationCode,
            String blockedReason,
            Instant now) {
        if (roomId == null || senderId == null) {
            return null;
        }
        ChatRoom room = chatRoomRepository.findById(roomId).orElse(null);
        User sender = userRepository.findById(senderId).orElse(null);
        if (room == null || sender == null) {
            return null;
        }

        Instant sentAt = nextMonotonicSentAt(roomId, now);
        ChatMessage blocked = new ChatMessage();
        blocked.setChatRoom(room);
        blocked.setSender(sender);
        blocked.setMessageContent(originalContent == null ? "" : originalContent.trim());
        blocked.setDeliveryStatus(ChatMessageDeliveryStatus.BLOCKED);
        blocked.setSafetyWarning(true);
        blocked.setSafetyWarningCode(violationCode.name());
        blocked.setBlockedReason(blockedReason);
        blocked.setSentAt(sentAt);
        ChatMessage saved = chatMessageRepository.save(blocked);
        return chatMapper.toMessage(saved);
    }

    private Instant nextMonotonicSentAt(UUID roomId, Instant now) {
        Instant latest = chatMessageRepository.findFirstByChatRoomIdOrderBySentAtDesc(roomId)
                .map(ChatMessage::getSentAt)
                .orElse(null);
        if (latest != null && !now.isAfter(latest)) {
            return latest.plusMillis(1);
        }
        return now;
    }

    static String buildBlockWarningMessage(
            ChatSafetyViolationCode code,
            int strikeCount,
            int maxStrikesBeforeMute,
            boolean isMuted,
            int muteMinutes) {
        if (isMuted) {
            return code.getDefaultMessageVi()
                    + " Bạn đã vi phạm " + strikeCount + "/" + maxStrikesBeforeMute
                    + " lần nên tài khoản bị tạm khóa gửi tin nhắn trong " + muteMinutes + " phút.";
        }
        int remaining = Math.max(0, maxStrikesBeforeMute - strikeCount);
        return code.getDefaultMessageVi()
                + " (Cảnh báo lần " + strikeCount + "/" + maxStrikesBeforeMute
                + " — còn " + remaining + " lần trước khi bị tạm khóa gửi tin " + muteMinutes + " phút).";
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        String trimmed = s.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    record RecordedPenalty(
            int strikeCount,
            int maxStrikesBeforeMute,
            Instant mutedUntil,
            long remainingMuteSeconds,
            String warningMessage,
            ChatMessageDto blockedMessage) {
    }
}
