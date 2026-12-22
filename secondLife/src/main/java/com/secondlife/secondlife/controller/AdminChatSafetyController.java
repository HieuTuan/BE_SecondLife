package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.dto.request.UnmuteChatUserRequest;
import com.secondlife.secondlife.dto.request.UpdateChatSafetyPolicyRequest;
import com.secondlife.secondlife.dto.response.AdminChatSafetySummaryResponse;
import com.secondlife.secondlife.dto.response.AdminChatSafetyViolationResponse;
import com.secondlife.secondlife.dto.response.AdminChatUserSafetyStateResponse;
import com.secondlife.secondlife.dto.response.ChatSafetyPolicyResponse;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.ChatSafetyModerationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/chat-safety")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminChatSafetyController {

    private final ChatSafetyModerationService chatSafetyModerationService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/policy")
    public ResponseEntity<ApiResponse<ChatSafetyPolicyResponse>> getPolicy() {
        return ResponseEntity.ok(ApiResponse.success(chatSafetyModerationService.getPolicy()));
    }

    @PutMapping("/policy")
    public ResponseEntity<ApiResponse<ChatSafetyPolicyResponse>> updatePolicy(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody UpdateChatSafetyPolicyRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(chatSafetyModerationService.updatePolicy(adminId, request)));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AdminChatSafetySummaryResponse>> getSummary() {
        return ResponseEntity.ok(ApiResponse.success(chatSafetyModerationService.getAdminSummary()));
    }

    @GetMapping("/violations")
    public ResponseEntity<ApiResponse<Page<AdminChatSafetyViolationResponse>>> listViolations(
            @RequestParam(required = false) String violationCode,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID roomId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                chatSafetyModerationService.searchViolations(
                        violationCode, search, roomId, PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 100)))));
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<Page<AdminChatUserSafetyStateResponse>>> listUsers(
            @RequestParam(defaultValue = "false") boolean mutedOnly,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                chatSafetyModerationService.listFlaggedOrMutedUsers(
                        mutedOnly, search, PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 100)))));
    }

    @PostMapping("/users/{userId}/unmute")
    public ResponseEntity<ApiResponse<AdminChatUserSafetyStateResponse>> unmuteUser(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID userId,
            @Valid @RequestBody(required = false) UnmuteChatUserRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(ApiResponse.success(
                chatSafetyModerationService.unmuteUser(adminId, userId, reason)));
    }
}
