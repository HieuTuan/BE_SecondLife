package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.response.WithdrawalMobileUploadSessionResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

public interface WithdrawalMobileUploadSessionService {
    long getMaxEvidenceFileBytes();

    WithdrawalMobileUploadSessionResponse createSession(UUID staffId, UUID withdrawalId);

    WithdrawalMobileUploadSessionResponse createUserSession(UUID userId, UUID withdrawalId,
                                                            String purpose, Integer maxFiles);

    WithdrawalMobileUploadSessionResponse getSessionStatusForStaff(UUID staffId, UUID withdrawalId, String sessionId);

    WithdrawalMobileUploadSessionResponse getSessionStatusForUser(UUID userId, UUID withdrawalId, String sessionId);

    WithdrawalMobileUploadSessionResponse getPublicSessionInfo(String token);

    WithdrawalMobileUploadSessionResponse uploadEvidenceWithToken(String token, MultipartFile file);

    void cleanupExpiredSessions();
}
