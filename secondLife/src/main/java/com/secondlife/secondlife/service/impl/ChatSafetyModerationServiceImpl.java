package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.UpdateChatSafetyPolicyRequest;
import com.secondlife.secondlife.dto.response.AdminChatSafetySummaryResponse;
import com.secondlife.secondlife.dto.response.AdminChatSafetyViolationResponse;
import com.secondlife.secondlife.dto.response.AdminChatUserSafetyStateResponse;
import com.secondlife.secondlife.dto.response.ChatSafetyPolicyResponse;
import com.secondlife.secondlife.dto.response.ChatSafetyStatusResponse;
import com.secondlife.secondlife.entity.ChatMessage;
import com.secondlife.secondlife.entity.ChatSafetyPolicy;
import com.secondlife.secondlife.entity.ChatSafetyViolation;
import com.secondlife.secondlife.entity.ChatUserSafetyState;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.ChatMessageDeliveryStatus;
import com.secondlife.secondlife.enums.ChatSafetyViolationCode;
import com.secondlife.secondlife.exception.ChatSafetyBlockedException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.repository.ChatMessageRepository;
import com.secondlife.secondlife.repository.ChatSafetyPolicyRepository;
import com.secondlife.secondlife.repository.ChatSafetyViolationRepository;
import com.secondlife.secondlife.repository.ChatUserSafetyStateRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.ChatSafetyModerationService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatSafetyModerationServiceImpl implements ChatSafetyModerationService {

    private static final String SYSTEM_PREFIX = "SYSTEM:";
    private static final Set<String> ALLOWED_SYSTEM_TYPES = Set.of(
            "OFFER", "INSPECTION_PROPOSAL", "PRODUCT_REF", "SYSTEM"
    );

    private final ChatSafetyPolicyRepository policyRepository;
    private final ChatSafetyViolationRepository violationRepository;
    private final ChatUserSafetyStateRepository stateRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final UserRepository userRepository;
    private final ChatOffPlatformDetector detector;
    private final ChatSafetyViolationRecorder recorder;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(readOnly = true)
    public void validateOutgoingMessage(UUID roomId, UUID postId, UUID senderId, String messageContent) {
        if (messageContent == null || messageContent.isBlank()) {
            return;
        }
        ChatSafetyPolicy policy = loadActivePolicy();
        if (!policy.isEnabled()) {
            return;
        }

        // 1. Check whether user is currently muted
        Instant now = Instant.now();
        ChatUserSafetyState currentState = stateRepository.findById(senderId).orElse(null);
        if (currentState != null && currentState.getMutedUntil() != null && currentState.getMutedUntil().isAfter(now)) {
            long remainingSeconds = Math.max(1L, ChronoUnit.SECONDS.between(now, currentState.getMutedUntil()));
            long remainingMinutes = Math.max(1L, (remainingSeconds + 59) / 60);
            throw new ChatSafetyBlockedException(
                    "CHAT_USER_MUTED",
                    ChatSafetyViolationCode.USER_TEMPORARILY_MUTED,
                    ChatSafetyViolationCode.USER_TEMPORARILY_MUTED.getTitleVi(),
                    "Bạn đang bị tạm khóa gửi tin nhắn do vi phạm quy tắc an toàn chat nhiều lần liên tiếp. Vui lòng thử lại sau khoảng "
                            + remainingMinutes + " phút.",
                    currentState.getRecentViolationCount(),
                    policy.getMaxStrikesBeforeMute(),
                    currentState.getMutedUntil(),
                    remainingSeconds
            );
        }

        // 2. Inspect SYSTEM: prefix carefully (allow genuine structured payloads, still scan user notes, block spoofing)
        String textToScan = extractUserTextToScan(messageContent);
        if (textToScan == null || textToScan.isBlank()) {
            return;
        }

        // 3. Single-message deterministic scan
        Optional<ChatOffPlatformDetector.DetectionMatch> match = detector.scanSingleMessage(textToScan);

        // 4. Sliding-window cross-message split bypass check
        if (match.isEmpty() && policy.isSplitMessageCheckEnabled() && roomId != null) {
            int historyCount = Math.max(1, Math.min(policy.getSplitMessageHistoryCount(), 10));
            int windowMinutes = Math.max(1, Math.min(policy.getSplitMessageWindowMinutes(), 60));
            Instant since = now.minus(windowMinutes, ChronoUnit.MINUTES);
            List<ChatMessage> recentDesc = chatMessageRepository
                    .findByChatRoomIdAndSenderIdAndDeliveryStatusAndSentAtAfterOrderBySentAtDesc(
                            roomId, senderId, ChatMessageDeliveryStatus.SENT, since, PageRequest.of(0, historyCount));
            if (!recentDesc.isEmpty()) {
                List<String> recentOldestFirst = new ArrayList<>();
                for (int i = recentDesc.size() - 1; i >= 0; i--) {
                    String content = recentDesc.get(i).getMessageContent();
                    String extracted = extractUserTextToScan(content);
                    if (extracted != null && !extracted.isBlank()) {
                        recentOldestFirst.add(extracted);
                    }
                }
                match = detector.scanWithRecentHistory(textToScan, recentOldestFirst);
            }
        }

        if (match.isEmpty()) {
            return;
        }

        ChatOffPlatformDetector.DetectionMatch hit = match.get();
        ChatSafetyViolationRecorder.RecordedPenalty penalty = recorder.recordViolation(
                roomId, postId, senderId, textToScan, hit, policy);

        String warningMsg = (penalty.warningMessage() != null && !penalty.warningMessage().isBlank())
                ? penalty.warningMessage()
                : ChatSafetyViolationRecorder.buildBlockWarningMessage(
                        hit.violationCode(),
                        penalty.strikeCount(),
                        penalty.maxStrikesBeforeMute(),
                        penalty.mutedUntil() != null,
                        policy.getMuteDurationMinutes());
        log.warn("Blocked off-platform chat message from user={} in room={} code={} strike={}/{}",
                senderId, roomId, hit.violationCode(), penalty.strikeCount(), penalty.maxStrikesBeforeMute());

        throw new ChatSafetyBlockedException(
                penalty.mutedUntil() != null ? "CHAT_USER_MUTED" : "CHAT_SAFETY_BLOCKED",
                hit.violationCode(),
                hit.violationCode().getTitleVi(),
                warningMsg,
                penalty.strikeCount(),
                penalty.maxStrikesBeforeMute(),
                penalty.mutedUntil(),
                penalty.remainingMuteSeconds(),
                penalty.blockedMessage()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public ChatSafetyStatusResponse getUserSafetyStatus(UUID userId) {
        ChatSafetyPolicy policy = loadActivePolicy();
        Instant now = Instant.now();
        ChatUserSafetyState state = userId == null ? null : stateRepository.findById(userId).orElse(null);

        boolean muted = state != null && state.getMutedUntil() != null && state.getMutedUntil().isAfter(now);
        long remainingSeconds = muted ? Math.max(1L, ChronoUnit.SECONDS.between(now, state.getMutedUntil())) : 0L;
        int recentStrikes = 0;
        if (state != null && state.getWindowStartedAt() != null
                && !state.getWindowStartedAt().plus(policy.getStrikeWindowMinutes(), ChronoUnit.MINUTES).isBefore(now)) {
            recentStrikes = state.getRecentViolationCount();
        }

        return ChatSafetyStatusResponse.builder()
                .moderationEnabled(policy.isEnabled())
                .muted(muted)
                .mutedUntil(muted ? state.getMutedUntil() : null)
                .remainingMuteSeconds(remainingSeconds)
                .recentStrikeCount(recentStrikes)
                .maxStrikesBeforeMute(policy.getMaxStrikesBeforeMute())
                .muteDurationMinutes(policy.getMuteDurationMinutes())
                .bannerMessage("Giao dịch an toàn qua SecondLife Escrow: Không chia sẻ SĐT, số tài khoản, Zalo/Facebook hoặc chuyển khoản ngoài sàn. Hệ thống tự động chặn tin nhắn vi phạm.")
                .newRoomDialogTitle("Lưu ý an toàn trước khi trò chuyện")
                .newRoomRules(List.of(
                        "Không chia sẻ số điện thoại, số tài khoản ngân hàng, email hoặc liên kết mạng xã hội (Zalo, Facebook, Telegram...) trong khung chat.",
                        "Mọi giao dịch thanh toán và đặt cọc cần thực hiện qua Quỹ bảo lãnh Escrow và kiểm định của SecondLife để đảm bảo quyền lợi khi phát sinh tranh chấp.",
                        "Hệ thống tự động quét và chặn các tin nhắn vi phạm (bao gồm viết không dấu, nói lái hoặc tách nhỏ tin nhắn). Vi phạm "
                                + policy.getMaxStrikesBeforeMute() + " lần trong "
                                + policy.getStrikeWindowMinutes() + " phút sẽ bị tạm khóa gửi tin "
                                + policy.getMuteDurationMinutes() + " phút."
                ))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ChatSafetyPolicyResponse getPolicy() {
        return toPolicyResponse(loadActivePolicy());
    }

    @Override
    @Transactional
    public ChatSafetyPolicyResponse updatePolicy(UUID adminId, UpdateChatSafetyPolicyRequest request) {
        ChatSafetyPolicy policy = policyRepository.findByPolicyKey(ChatSafetyPolicy.DEFAULT_KEY)
                .orElseGet(() -> {
                    ChatSafetyPolicy fresh = new ChatSafetyPolicy();
                    fresh.setId(UUID.randomUUID());
                    fresh.setPolicyKey(ChatSafetyPolicy.DEFAULT_KEY);
                    return fresh;
                });

        policy.setEnabled(Boolean.TRUE.equals(request.enabled()));
        policy.setMaxStrikesBeforeMute(request.maxStrikesBeforeMute());
        policy.setStrikeWindowMinutes(request.strikeWindowMinutes());
        policy.setMuteDurationMinutes(request.muteDurationMinutes());
        policy.setSplitMessageCheckEnabled(Boolean.TRUE.equals(request.splitMessageCheckEnabled()));
        policy.setSplitMessageHistoryCount(request.splitMessageHistoryCount());
        policy.setSplitMessageWindowMinutes(request.splitMessageWindowMinutes());
        policy.setUpdatedBy(adminId);
        policy.setUpdatedAt(Instant.now());

        return toPolicyResponse(policyRepository.save(policy));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminChatSafetySummaryResponse getAdminSummary() {
        Instant now = Instant.now();
        long total = violationRepository.count();
        long last24h = violationRepository.countByCreatedAtAfter(now.minus(24, ChronoUnit.HOURS));
        long activeMuted = stateRepository.countByMutedUntilAfter(now);

        Map<String, Long> grouped = new LinkedHashMap<>();
        for (Object[] row : violationRepository.countGroupedByViolationCode()) {
            if (row != null && row.length >= 2 && row[0] != null && row[1] != null) {
                grouped.put(row[0].toString(), ((Number) row[1]).longValue());
            }
        }
        return AdminChatSafetySummaryResponse.builder()
                .totalViolations(total)
                .violationsLast24Hours(last24h)
                .activeMutedUsers(activeMuted)
                .countByViolationCode(grouped)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AdminChatSafetyViolationResponse> searchViolations(
            String violationCode, String search, UUID roomId, Pageable pageable) {
        String cleanCode = violationCode == null || violationCode.isBlank() ? null : violationCode.trim().toUpperCase(Locale.ROOT);
        String cleanSearch = search == null || search.isBlank() ? null : search.trim().toLowerCase(Locale.ROOT);
        Set<UUID> matchedSenderIds = cleanSearch == null ? null : findUserIdsMatching(cleanSearch);

        Specification<ChatSafetyViolation> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (cleanCode != null) {
                predicates.add(cb.equal(root.get("violationCode"), cleanCode));
            }
            if (roomId != null) {
                predicates.add(cb.equal(root.get("roomId"), roomId));
            }
            if (cleanSearch != null) {
                String pattern = "%" + cleanSearch + "%";
                List<Predicate> orList = new ArrayList<>();
                orList.add(cb.like(cb.lower(root.get("originalExcerpt")), pattern));
                orList.add(cb.like(cb.lower(root.get("normalizedExcerpt")), pattern));
                orList.add(cb.like(cb.lower(root.get("detectedPattern")), pattern));
                if (matchedSenderIds != null && !matchedSenderIds.isEmpty()) {
                    orList.add(root.get("senderId").in(matchedSenderIds));
                }
                predicates.add(cb.or(orList.toArray(new Predicate[0])));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Pageable sorted = PageRequest.of(
                pageable.getPageNumber(),
                Math.min(Math.max(pageable.getPageSize(), 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<ChatSafetyViolation> page = violationRepository.findAll(spec, sorted);
        Set<UUID> senderIds = page.getContent().stream().map(ChatSafetyViolation::getSenderId).collect(Collectors.toSet());
        Map<UUID, User> usersById = senderIds.isEmpty()
                ? Collections.emptyMap()
                : userRepository.findAllById(senderIds).stream().collect(Collectors.toMap(User::getId, Function.identity()));

        return page.map(v -> {
            User sender = usersById.get(v.getSenderId());
            return AdminChatSafetyViolationResponse.builder()
                    .id(v.getId())
                    .roomId(v.getRoomId())
                    .postId(v.getPostId())
                    .senderId(v.getSenderId())
                    .senderEmail(sender != null ? sender.getEmail() : null)
                    .senderName(resolveDisplayName(sender))
                    .violationCode(v.getViolationCode())
                    .ruleLabel(v.getRuleLabel())
                    .originalExcerpt(v.getOriginalExcerpt())
                    .normalizedExcerpt(v.getNormalizedExcerpt())
                    .detectedPattern(v.getDetectedPattern())
                    .strikeNumber(v.getStrikeNumber())
                    .mutedUntil(v.getMutedUntil())
                    .createdAt(v.getCreatedAt())
                    .build();
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AdminChatUserSafetyStateResponse> listFlaggedOrMutedUsers(
            boolean mutedOnly, String search, Pageable pageable) {
        Instant now = Instant.now();
        String cleanSearch = search == null || search.isBlank() ? null : search.trim().toLowerCase(Locale.ROOT);
        Set<UUID> matchedUserIds = cleanSearch == null ? null : findUserIdsMatching(cleanSearch);

        Specification<ChatUserSafetyState> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (mutedOnly) {
                predicates.add(cb.greaterThan(root.get("mutedUntil"), now));
            }
            if (cleanSearch != null) {
                if (matchedUserIds == null || matchedUserIds.isEmpty()) {
                    predicates.add(cb.disjunction());
                } else {
                    predicates.add(root.get("userId").in(matchedUserIds));
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Pageable sorted = PageRequest.of(
                pageable.getPageNumber(),
                Math.min(Math.max(pageable.getPageSize(), 1), 100),
                Sort.by(Sort.Direction.DESC, "updatedAt"));

        Page<ChatUserSafetyState> page = stateRepository.findAll(spec, sorted);
        Set<UUID> ids = page.getContent().stream().map(ChatUserSafetyState::getUserId).collect(Collectors.toSet());
        Map<UUID, User> usersById = ids.isEmpty()
                ? Collections.emptyMap()
                : userRepository.findAllById(ids).stream().collect(Collectors.toMap(User::getId, Function.identity()));

        return page.map(st -> toAdminUserStateResponse(st, usersById.get(st.getUserId()), now));
    }

    @Override
    @Transactional
    public AdminChatUserSafetyStateResponse unmuteUser(UUID adminId, UUID targetUserId, String reason) {
        ChatUserSafetyState state = stateRepository.findById(targetUserId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hồ sơ an toàn chat của người dùng này"));
        Instant now = Instant.now();
        state.setMutedUntil(null);
        state.setRecentViolationCount(0);
        state.setWindowStartedAt(null);
        state.setUnmutedBy(adminId);
        state.setUnmutedAt(now);
        state.setUnmuteReason(reason == null || reason.isBlank() ? "Quản trị viên mở khóa thủ công" : reason.trim());
        state.setUpdatedAt(now);
        ChatUserSafetyState saved = stateRepository.save(state);
        User user = userRepository.findById(targetUserId).orElse(null);
        return toAdminUserStateResponse(saved, user, now);
    }

    private ChatSafetyPolicy loadActivePolicy() {
        return policyRepository.findByPolicyKey(ChatSafetyPolicy.DEFAULT_KEY)
                .orElseGet(ChatSafetyPolicy::new);
    }

    /**
     * Allows legitimate structured SYSTEM JSON payloads (OFFER, PRODUCT_REF, SYSTEM) to pass,
     * extracts free-text user notes inside INSPECTION_PROPOSAL for scanning, and scans any spoofed
     * "SYSTEM: ..." plain text sent directly by a user.
     */
    String extractUserTextToScan(String messageContent) {
        if (messageContent == null || messageContent.isBlank()) {
            return null;
        }
        String trimmed = messageContent.trim();
        if (!trimmed.startsWith(SYSTEM_PREFIX)) {
            return trimmed;
        }
        String body = trimmed.substring(SYSTEM_PREFIX.length()).trim();
        if (!body.startsWith("{")) {
            // Spoofed plain text starting with "SYSTEM:" -> scan it!
            return body;
        }
        try {
            JsonNode parsed = objectMapper.readTree(body);
            String type = parsed.path("type").asText("");
            if (!ALLOWED_SYSTEM_TYPES.contains(type)) {
                return body;
            }
            if ("INSPECTION_PROPOSAL".equals(type)) {
                String note = parsed.path("note").asText("").trim();
                return note.isEmpty() ? null : note;
            }
            return null;
        } catch (Exception ex) {
            return body;
        }
    }

    private Set<UUID> findUserIdsMatching(String lowerQuery) {
        return userRepository.findAll().stream()
                .filter(u -> (u.getEmail() != null && u.getEmail().toLowerCase(Locale.ROOT).contains(lowerQuery))
                        || (resolveDisplayName(u) != null && resolveDisplayName(u).toLowerCase(Locale.ROOT).contains(lowerQuery)))
                .map(User::getId)
                .collect(Collectors.toSet());
    }

    private static String resolveDisplayName(User user) {
        if (user == null) return null;
        if (user.getProfile() != null && user.getProfile().getFullName() != null && !user.getProfile().getFullName().isBlank()) {
            return user.getProfile().getFullName();
        }
        return user.getEmail();
    }

    private static ChatSafetyPolicyResponse toPolicyResponse(ChatSafetyPolicy p) {
        return ChatSafetyPolicyResponse.builder()
                .id(p.getId())
                .policyKey(p.getPolicyKey())
                .enabled(p.isEnabled())
                .maxStrikesBeforeMute(p.getMaxStrikesBeforeMute())
                .strikeWindowMinutes(p.getStrikeWindowMinutes())
                .muteDurationMinutes(p.getMuteDurationMinutes())
                .splitMessageCheckEnabled(p.isSplitMessageCheckEnabled())
                .splitMessageHistoryCount(p.getSplitMessageHistoryCount())
                .splitMessageWindowMinutes(p.getSplitMessageWindowMinutes())
                .updatedBy(p.getUpdatedBy())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    private static AdminChatUserSafetyStateResponse toAdminUserStateResponse(
            ChatUserSafetyState st, User user, Instant now) {
        boolean muted = st.getMutedUntil() != null && st.getMutedUntil().isAfter(now);
        long remainingSeconds = muted ? Math.max(1L, ChronoUnit.SECONDS.between(now, st.getMutedUntil())) : 0L;
        return AdminChatUserSafetyStateResponse.builder()
                .userId(st.getUserId())
                .email(user != null ? user.getEmail() : null)
                .fullName(resolveDisplayName(user))
                .muted(muted)
                .mutedUntil(muted ? st.getMutedUntil() : null)
                .remainingMuteSeconds(remainingSeconds)
                .recentViolationCount(st.getRecentViolationCount())
                .totalViolations(st.getTotalViolations())
                .lastViolationAt(st.getLastViolationAt())
                .lastViolationCode(st.getLastViolationCode())
                .unmutedAt(st.getUnmutedAt())
                .unmuteReason(st.getUnmuteReason())
                .build();
    }
}
