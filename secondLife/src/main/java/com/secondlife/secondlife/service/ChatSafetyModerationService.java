package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.request.UpdateChatSafetyPolicyRequest;
import com.secondlife.secondlife.dto.response.AdminChatSafetySummaryResponse;
import com.secondlife.secondlife.dto.response.AdminChatSafetyViolationResponse;
import com.secondlife.secondlife.dto.response.AdminChatUserSafetyStateResponse;
import com.secondlife.secondlife.dto.response.ChatSafetyPolicyResponse;
import com.secondlife.secondlife.dto.response.ChatSafetyStatusResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface ChatSafetyModerationService {

    void validateOutgoingMessage(UUID roomId, UUID postId, UUID senderId, String messageContent);

    ChatSafetyStatusResponse getUserSafetyStatus(UUID userId);

    ChatSafetyPolicyResponse getPolicy();

    ChatSafetyPolicyResponse updatePolicy(UUID adminId, UpdateChatSafetyPolicyRequest request);

    AdminChatSafetySummaryResponse getAdminSummary();

    Page<AdminChatSafetyViolationResponse> searchViolations(String violationCode, String search, UUID roomId, Pageable pageable);

    Page<AdminChatUserSafetyStateResponse> listFlaggedOrMutedUsers(boolean mutedOnly, String search, Pageable pageable);

    AdminChatUserSafetyStateResponse unmuteUser(UUID adminId, UUID targetUserId, String reason);
}
