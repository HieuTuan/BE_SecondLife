package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.UpdateChatSafetyPolicyRequest;
import com.secondlife.secondlife.dto.response.ChatMessageDto;
import com.secondlife.secondlife.entity.ChatMessage;
import com.secondlife.secondlife.entity.ChatSafetyPolicy;
import com.secondlife.secondlife.entity.ChatUserSafetyState;
import com.secondlife.secondlife.enums.ChatMessageDeliveryStatus;
import com.secondlife.secondlife.enums.ChatSafetyViolationCode;
import com.secondlife.secondlife.exception.ChatSafetyBlockedException;
import com.secondlife.secondlife.repository.ChatMessageRepository;
import com.secondlife.secondlife.repository.ChatSafetyPolicyRepository;
import com.secondlife.secondlife.repository.ChatSafetyViolationRepository;
import com.secondlife.secondlife.repository.ChatUserSafetyStateRepository;
import com.secondlife.secondlife.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatSafetyModerationServiceImplTest {

    @Mock private ChatSafetyPolicyRepository policyRepository;
    @Mock private ChatSafetyViolationRepository violationRepository;
    @Mock private ChatUserSafetyStateRepository stateRepository;
    @Mock private ChatMessageRepository chatMessageRepository;
    @Mock private UserRepository userRepository;
    @Mock private ChatSafetyViolationRecorder recorder;

    private ChatSafetyModerationServiceImpl service;
    private ChatSafetyPolicy policy;

    @BeforeEach
    void setUp() {
        service = new ChatSafetyModerationServiceImpl(
                policyRepository,
                violationRepository,
                stateRepository,
                chatMessageRepository,
                userRepository,
                new ChatOffPlatformDetector(),
                recorder,
                new ObjectMapper());
        policy = new ChatSafetyPolicy();
        policy.setEnabled(true);
        policy.setMaxStrikesBeforeMute(3);
        policy.setStrikeWindowMinutes(60);
        policy.setMuteDurationMinutes(15);
        policy.setSplitMessageCheckEnabled(true);
        policy.setSplitMessageHistoryCount(4);
        policy.setSplitMessageWindowMinutes(5);
    }

    @Test
    @DisplayName("Allows valid SYSTEM OFFER JSON but blocks spoofed SYSTEM plain text and INSPECTION_PROPOSAL notes with phone")
    void systemMessageWhitelistAndAntiSpoofing() {
        UUID roomId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        when(policyRepository.findByPolicyKey(ChatSafetyPolicy.DEFAULT_KEY)).thenReturn(Optional.of(policy));
        when(stateRepository.findById(senderId)).thenReturn(Optional.empty());

        // Valid OFFER JSON passes without hitting recorder
        assertDoesNotThrow(() -> service.validateOutgoingMessage(
                roomId, postId, senderId,
                "SYSTEM: {\"type\":\"OFFER\",\"price\":4500000,\"status\":\"PENDING\"}"));
        verify(recorder, never()).recordViolation(any(), any(), any(), any(), any(), any());

        // Spoofed SYSTEM: plain text with phone MUST be blocked
        ChatMessageDto blockedDto = ChatMessageDto.builder()
                .id(UUID.randomUUID())
                .conversationId(roomId)
                .senderId(senderId)
                .messageContent("gọi 0987654321 nhé")
                .sentAt(Instant.now())
                .deliveryStatus(ChatMessageDeliveryStatus.BLOCKED)
                .safetyWarning(true)
                .safetyWarningCode(ChatSafetyViolationCode.PHONE_NUMBER_DETECTED.name())
                .blockedReason("Phát hiện số điện thoại.")
                .build();
        when(recorder.recordViolation(eq(roomId), eq(postId), eq(senderId), any(), any(), any()))
                .thenReturn(new ChatSafetyViolationRecorder.RecordedPenalty(1, 3, null, 0L, "Phát hiện số điện thoại.", blockedDto));

        ChatSafetyBlockedException spoofEx = assertThrows(ChatSafetyBlockedException.class, () ->
                service.validateOutgoingMessage(roomId, postId, senderId, "SYSTEM: gọi 0987654321 nhé"));
        assertEquals("CHAT_SAFETY_BLOCKED", spoofEx.getErrorCode());
        assertEquals(ChatSafetyViolationCode.PHONE_NUMBER_DETECTED, spoofEx.getViolationCode());
        assertNotNull(spoofEx.getBlockedMessage());
        assertEquals(ChatMessageDeliveryStatus.BLOCKED, spoofEx.getBlockedMessage().deliveryStatus());

        // INSPECTION_PROPOSAL with phone in note MUST also be blocked
        ChatSafetyBlockedException noteEx = assertThrows(ChatSafetyBlockedException.class, () ->
                service.validateOutgoingMessage(roomId, postId, senderId,
                        "SYSTEM: {\"type\":\"INSPECTION_PROPOSAL\",\"note\":\"lh zalo 0912345678\"}"));
        assertEquals("CHAT_SAFETY_BLOCKED", noteEx.getErrorCode());
    }

    @Test
    @DisplayName("Immediately blocks muted users with CHAT_USER_MUTED and remaining seconds")
    void blocksAlreadyMutedUserImmediately() {
        UUID roomId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        ChatUserSafetyState mutedState = new ChatUserSafetyState();
        mutedState.setUserId(senderId);
        mutedState.setRecentViolationCount(3);
        mutedState.setMutedUntil(Instant.now().plus(10, ChronoUnit.MINUTES));

        when(policyRepository.findByPolicyKey(ChatSafetyPolicy.DEFAULT_KEY)).thenReturn(Optional.of(policy));
        when(stateRepository.findById(senderId)).thenReturn(Optional.of(mutedState));

        ChatSafetyBlockedException ex = assertThrows(ChatSafetyBlockedException.class, () ->
                service.validateOutgoingMessage(roomId, postId, senderId, "Chào shop máy còn không?"));
        assertEquals("CHAT_USER_MUTED", ex.getErrorCode());
        assertEquals(ChatSafetyViolationCode.USER_TEMPORARILY_MUTED, ex.getViolationCode());
        assertTrue(ex.getRemainingMuteSeconds() > 0);
        verify(recorder, never()).recordViolation(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Detects split-message bypass using recent messages from the same sender")
    void detectsSplitMessageFromRecentChatHistory() {
        UUID roomId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();

        ChatMessage m2 = new ChatMessage();
        m2.setMessageContent("654");
        ChatMessage m1 = new ChatMessage();
        m1.setMessageContent("0987");

        when(policyRepository.findByPolicyKey(ChatSafetyPolicy.DEFAULT_KEY)).thenReturn(Optional.of(policy));
        when(stateRepository.findById(senderId)).thenReturn(Optional.empty());
        when(chatMessageRepository.findByChatRoomIdAndSenderIdAndDeliveryStatusAndSentAtAfterOrderBySentAtDesc(
                eq(roomId), eq(senderId), eq(ChatMessageDeliveryStatus.SENT), any(), any()))
                .thenReturn(List.of(m2, m1)); // DESC order
        when(recorder.recordViolation(eq(roomId), eq(postId), eq(senderId), any(), any(), any()))
                .thenReturn(new ChatSafetyViolationRecorder.RecordedPenalty(
                        3, 3, Instant.now().plus(15, ChronoUnit.MINUTES), 900L, "Tách nhỏ thông tin", null));

        ChatSafetyBlockedException ex = assertThrows(ChatSafetyBlockedException.class, () ->
                service.validateOutgoingMessage(roomId, postId, senderId, "321"));
        assertEquals("CHAT_USER_MUTED", ex.getErrorCode());
        assertEquals(ChatSafetyViolationCode.SPLIT_MESSAGE_BYPASS, ex.getViolationCode());
        assertNotNull(ex.getMutedUntil());
    }

    @Test
    @DisplayName("Admin can update configurable chat safety policy and manually unmute a user")
    void adminCanUpdatePolicyAndUnmuteUser() {
        UUID adminId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        when(policyRepository.findByPolicyKey(ChatSafetyPolicy.DEFAULT_KEY)).thenReturn(Optional.of(policy));
        when(policyRepository.save(any(ChatSafetyPolicy.class))).thenAnswer(inv -> inv.getArgument(0));

        var updated = service.updatePolicy(adminId, new UpdateChatSafetyPolicyRequest(
                true, 5, 120, 30, true, 6, 10));
        assertEquals(5, updated.maxStrikesBeforeMute());
        assertEquals(120, updated.strikeWindowMinutes());
        assertEquals(30, updated.muteDurationMinutes());
        assertEquals(6, updated.splitMessageHistoryCount());
        assertEquals(10, updated.splitMessageWindowMinutes());

        ChatUserSafetyState state = new ChatUserSafetyState();
        state.setUserId(targetId);
        state.setRecentViolationCount(3);
        state.setMutedUntil(Instant.now().plus(15, ChronoUnit.MINUTES));
        when(stateRepository.findById(targetId)).thenReturn(Optional.of(state));
        when(stateRepository.save(any(ChatUserSafetyState.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(targetId)).thenReturn(Optional.empty());

        var unmuted = service.unmuteUser(adminId, targetId, "Đã xác minh nhầm lẫn");
        assertFalse(unmuted.muted());
        assertEquals(0, unmuted.recentViolationCount());
        assertEquals("Đã xác minh nhầm lẫn", unmuted.unmuteReason());
    }
}
