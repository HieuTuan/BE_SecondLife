package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.common.PageableUtils;
import com.secondlife.secondlife.dto.request.AcceptPolicyRequest;
import com.secondlife.secondlife.dto.request.CreatePolicyDraftRequest;
import com.secondlife.secondlife.dto.request.PolicyLifecycleActionRequest;
import com.secondlife.secondlife.dto.request.PublishPolicyVersionRequest;
import com.secondlife.secondlife.dto.request.SchedulePolicyVersionRequest;
import com.secondlife.secondlife.dto.request.UpdatePolicyDraftRequest;
import com.secondlife.secondlife.dto.response.PendingPoliciesResponse;
import com.secondlife.secondlife.dto.response.PolicyAcceptanceStatusResponse;
import com.secondlife.secondlife.dto.response.PolicyConsentStatsResponse;
import com.secondlife.secondlife.dto.response.PolicyUserAcceptanceItemResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionAuditResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionCompareResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionSummaryResponse;
import com.secondlife.secondlife.entity.PolicyVersion;
import com.secondlife.secondlife.entity.PolicyVersionAudit;
import com.secondlife.secondlife.entity.Role;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.entity.UserPolicyAcceptance;
import com.secondlife.secondlife.entity.UserPolicyAcceptanceEvent;
import com.secondlife.secondlife.enums.PolicyAcceptanceContext;
import com.secondlife.secondlife.enums.PolicyAcceptanceSource;
import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyAuditAction;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.ForbiddenException;
import com.secondlife.secondlife.exception.InvalidRequestFieldException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.repository.PolicyVersionAuditRepository;
import com.secondlife.secondlife.repository.PolicyVersionRepository;
import com.secondlife.secondlife.repository.UserPolicyAcceptanceEventRepository;
import com.secondlife.secondlife.repository.UserPolicyAcceptanceRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.PolicyService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PolicyServiceImpl implements PolicyService {

    private static final String INITIAL_TOS_RESOURCE = "policies/terms-of-service-v1.0.0.md";
    private static final String INITIAL_TOS_VERSION = "1.0.0";
    private static final String INITIAL_TOS_TITLE = "Điều khoản sử dụng và Quy chế hoạt động SecondLife";
    private static final String DEFAULT_LANGUAGE = "vi";
    private static final Set<PolicyVersionStatus> PUBLISHED_STATUSES = Set.of(
            PolicyVersionStatus.ACTIVE,
            PolicyVersionStatus.SUPERSEDED,
            PolicyVersionStatus.ARCHIVED
    );
    private static final Set<String> ADMIN_VERSION_SORT_FIELDS = Set.of(
            "updatedAt", "createdAt", "publishedAt", "effectiveAt", "version", "title", "status"
    );
    private static final Set<String> AUDIT_SORT_FIELDS = Set.of("createdAt", "action", "version");
    private static final Duration EVENT_RETRY_DEDUP_WINDOW = Duration.ofSeconds(5);

    private static final long CACHE_TTL_MS = 30_000L;
    private static final int MAX_USER_CONSENT_CACHE_ENTRIES = 10_000;

    private static final Pattern UNSAFE_SCRIPT_PATTERN = Pattern.compile("<\\s*script\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNSAFE_JS_URI_PATTERN = Pattern.compile("javascript\\s*:", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNSAFE_EVENT_HANDLER_PATTERN = Pattern.compile("\\bon[a-z]{2,20}\\s*=", Pattern.CASE_INSENSITIVE);
    private static final Pattern SEMVER_PATTERN = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)$");

    private final PolicyVersionRepository policyVersionRepository;
    private final UserPolicyAcceptanceRepository acceptanceRepository;
    private final UserPolicyAcceptanceEventRepository eventRepository;
    private final UserRepository userRepository;
    private final PolicyVersionAuditRepository auditRepository;

    private volatile CachedActivePolicies activeMandatoryCache;
    private final ConcurrentHashMap<String, CachedBoolean> userConsentCache = new ConcurrentHashMap<>();

    private record CachedActivePolicies(List<PolicyVersion> policies, long expiresAtMillis) {}

    private record CachedBoolean(boolean value, long expiresAtMillis) {}

    // ======================== PUBLIC & USER-FACING METHODS ========================

    @Override
    @Transactional(readOnly = true)
    public PolicyVersionResponse getCurrentPolicy(PolicyType type) {
        return getCurrentPolicy(type, PolicyAudience.ALL_USERS, DEFAULT_LANGUAGE);
    }

    @Override
    @Transactional(readOnly = true)
    public PolicyVersionResponse getCurrentPolicy(PolicyType type, PolicyAudience audience, String language) {
        PolicyType effectiveType = type != null ? type : PolicyType.TERMS_OF_SERVICE;
        PolicyAudience effectiveAudience = audience != null ? audience : PolicyAudience.ALL_USERS;
        String effectiveLanguage = normalizeLanguage(language);
        PolicyVersion active = requireActivePolicy(effectiveType, effectiveAudience, effectiveLanguage);
        return toResponse(active);
    }

    @Override
    @Transactional(readOnly = true)
    public PolicyVersionResponse getPublishedPolicyVersion(UUID versionId) {
        PolicyVersion version = policyVersionRepository.findByIdAndStatusIn(versionId, PUBLISHED_STATUSES)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách đã công bố"));
        return toResponse(version);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PolicyVersionSummaryResponse> listPublishedVersions(PolicyType type) {
        PolicyType effectiveType = type != null ? type : PolicyType.TERMS_OF_SERVICE;
        return policyVersionRepository
                .findByPolicyTypeAndStatusInOrderByPublishedAtDesc(effectiveType, PUBLISHED_STATUSES)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PolicyVersionSummaryResponse> listPublishedVersions(PolicyType type, PolicyAudience audience, String language) {
        if (audience == null && (language == null || language.isBlank())) {
            return listPublishedVersions(type);
        }
        PolicyType effectiveType = type != null ? type : PolicyType.TERMS_OF_SERVICE;
        PolicyAudience effectiveAudience = audience != null ? audience : PolicyAudience.ALL_USERS;
        String effectiveLanguage = normalizeLanguage(language);
        return policyVersionRepository
                .findByPolicyTypeAndAudienceAndLanguageAndStatusInOrderByPublishedAtDesc(
                        effectiveType, effectiveAudience, effectiveLanguage, PUBLISHED_STATUSES)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PolicyVersion validateExplicitAcceptance(Boolean acceptTerms, UUID policyVersionId, PolicyType type) {
        if (!Boolean.TRUE.equals(acceptTerms)) {
            throw new InvalidRequestFieldException(
                    "acceptTerms",
                    "Bạn phải đọc và xác nhận đồng ý với Điều khoản sử dụng và Quy chế hoạt động hiện hành của SecondLife."
            );
        }
        if (policyVersionId == null) {
            throw new InvalidRequestFieldException(
                    "acceptedPolicyVersionId",
                    "Thiếu mã phiên bản chính sách cần xác nhận. Vui lòng tải lại trang và thử lại."
            );
        }
        PolicyType effectiveType = type != null ? type : PolicyType.TERMS_OF_SERVICE;
        PolicyVersion active = requireActivePolicy(effectiveType, PolicyAudience.ALL_USERS, DEFAULT_LANGUAGE);
        if (!active.getId().equals(policyVersionId)) {
            throw new ConflictException(
                    "Chính sách đã được cập nhật lên phiên bản mới (" + active.getVersion()
                            + "). Vui lòng tải lại nội dung và xác nhận phiên bản hiện hành."
            );
        }
        return active;
    }

    @Override
    @Transactional
    public void recordAcceptance(
            User user,
            PolicyVersion version,
            PolicyAcceptanceSource source,
            PolicyAcceptanceContext context
    ) {
        recordAcceptance(user, version, source, context, DEFAULT_LANGUAGE);
    }

    @Override
    @Transactional
    public void recordAcceptance(
            User user,
            PolicyVersion version,
            PolicyAcceptanceSource source,
            PolicyAcceptanceContext context,
            String locale
    ) {
        if (user == null || user.getId() == null || version == null || version.getId() == null) {
            throw new IllegalArgumentException("User and policy version are required to record policy acceptance");
        }
        Instant now = Instant.now();
        PolicyAcceptanceSource safeSource = source != null ? source : PolicyAcceptanceSource.API;
        PolicyAcceptanceContext safeContext = context != null ? context : PolicyAcceptanceContext.LOGIN;
        String safeLocale = normalizeLanguage(locale);
        String roleSnapshot = formatRolesSnapshot(user);
        String contentHash = version.getContentHash();

        UserPolicyAcceptance existing = acceptanceRepository
                .findByUserIdAndPolicyVersionId(user.getId(), version.getId())
                .orElse(null);

        if (existing != null) {
            existing.setLastConfirmedAt(now);
            existing.setSource(safeSource);
            existing.setContext(safeContext);
            if (existing.getContentHash() == null && contentHash != null) {
                existing.setContentHash(contentHash);
            }
            if (roleSnapshot != null) {
                existing.setAcceptedRoles(roleSnapshot);
            }
            existing.setLocale(safeLocale);
            acceptanceRepository.save(existing);
        } else {
            UserPolicyAcceptance acceptance = new UserPolicyAcceptance();
            acceptance.setUser(user);
            acceptance.setPolicyVersion(version);
            acceptance.setFirstAcceptedAt(now);
            acceptance.setLastConfirmedAt(now);
            acceptance.setSource(safeSource);
            acceptance.setContext(safeContext);
            acceptance.setAcceptedRoles(roleSnapshot);
            acceptance.setLocale(safeLocale);
            acceptance.setContentHash(contentHash);
            try {
                acceptanceRepository.saveAndFlush(acceptance);
            } catch (DataIntegrityViolationException concurrentEx) {
                UserPolicyAcceptance retryFound = acceptanceRepository
                        .findByUserIdAndPolicyVersionId(user.getId(), version.getId())
                        .orElseThrow(() -> concurrentEx);
                retryFound.setLastConfirmedAt(now);
                retryFound.setSource(safeSource);
                retryFound.setContext(safeContext);
                if (roleSnapshot != null) {
                    retryFound.setAcceptedRoles(roleSnapshot);
                }
                retryFound.setLocale(safeLocale);
                acceptanceRepository.save(retryFound);
            }
        }

        // Deduplicate rapid retry requests within 5 seconds to prevent duplicate audit rows
        Instant dedupSince = now.minus(EVENT_RETRY_DEDUP_WINDOW);
        boolean recentDuplicate = eventRepository.existsByUserIdAndPolicyVersionIdAndContextAndAcceptedAtAfter(
                user.getId(),
                version.getId(),
                safeContext,
                dedupSince
        );
        if (!recentDuplicate) {
            UserPolicyAcceptanceEvent event = new UserPolicyAcceptanceEvent();
            event.setUser(user);
            event.setPolicyVersion(version);
            event.setAcceptedAt(now);
            event.setSource(safeSource);
            event.setContext(safeContext);
            event.setAcceptedRoles(roleSnapshot);
            event.setLocale(safeLocale);
            event.setContentHash(contentHash);
            eventRepository.save(event);
        }

        evictUserConsentCache(user.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public PolicyAcceptanceStatusResponse getAcceptanceStatus(UUID userId, PolicyType type) {
        return getAcceptanceStatus(userId, type, PolicyAudience.ALL_USERS, DEFAULT_LANGUAGE);
    }

    @Override
    @Transactional(readOnly = true)
    public PolicyAcceptanceStatusResponse getAcceptanceStatus(
            UUID userId,
            PolicyType type,
            PolicyAudience audience,
            String language
    ) {
        PolicyType effectiveType = type != null ? type : PolicyType.TERMS_OF_SERVICE;
        PolicyAudience effectiveAudience = audience != null ? audience : PolicyAudience.ALL_USERS;
        String effectiveLanguage = normalizeLanguage(language);
        PolicyVersion active = requireActivePolicy(effectiveType, effectiveAudience, effectiveLanguage);

        List<UserPolicyAcceptance> history = findUserHistoryForScope(userId, effectiveType, effectiveAudience, effectiveLanguage);
        return buildAcceptanceStatus(active, history);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PolicyVersionResponse> getApplicableActivePolicies(UUID userId) {
        Set<String> roleCodes = resolveUserRoleCodes(userId);
        return policyVersionRepository.findByStatus(PolicyVersionStatus.ACTIVE).stream()
                .filter(p -> p.getAudience() != null && p.getAudience().matchesRoles(roleCodes))
                .sorted(Comparator.comparing(PolicyVersion::getPolicyType)
                        .thenComparing(PolicyVersion::getAudience)
                        .thenComparing(PolicyVersion::getLanguage))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PendingPoliciesResponse getPendingPolicies(UUID userId) {
        Set<String> roleCodes = resolveUserRoleCodes(userId);
        List<PolicyVersion> activeApplicable = policyVersionRepository.findByStatus(PolicyVersionStatus.ACTIVE).stream()
                .filter(p -> p.getAudience() != null && p.getAudience().matchesRoles(roleCodes))
                .sorted(Comparator.comparing(PolicyVersion::getPolicyType)
                        .thenComparing(PolicyVersion::getAudience)
                        .thenComparing(PolicyVersion::getLanguage))
                .toList();

        if (activeApplicable.isEmpty()) {
            return new PendingPoliciesResponse(false, 0, 0, List.of());
        }

        List<UserPolicyAcceptance> allUserAcceptances = acceptanceRepository.findAllByUserIdWithPolicyVersion(userId);
        List<PolicyAcceptanceStatusResponse> pending = new ArrayList<>();
        int mandatoryPendingCount = 0;

        for (PolicyVersion active : activeApplicable) {
            List<UserPolicyAcceptance> scopeHistory = allUserAcceptances.stream()
                    .filter(a -> matchesScope(a.getPolicyVersion(), active))
                    .toList();
            PolicyAcceptanceStatusResponse status = buildAcceptanceStatus(active, scopeHistory);
            boolean needsAction = !status.acceptedCurrentVersion()
                    && (active.isRequiresReacceptance() || status.lastAcceptedVersion() == null);
            if (needsAction) {
                pending.add(status);
                if (active.isMandatoryAcceptance() && status.requiresAcceptance()) {
                    mandatoryPendingCount++;
                }
            }
        }

        return new PendingPoliciesResponse(
                mandatoryPendingCount > 0,
                pending.size(),
                mandatoryPendingCount,
                pending
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<PolicyAcceptanceStatusResponse> getPendingMandatoryPoliciesFast(UUID userId, Set<String> roleCodes) {
        if (userId == null || roleCodes == null || roleCodes.isEmpty()) {
            return List.of();
        }
        List<PolicyVersion> activeMandatory = getCachedActiveMandatoryPolicies();
        if (activeMandatory.isEmpty()) {
            return List.of();
        }

        List<PolicyVersion> applicable = activeMandatory.stream()
                .filter(p -> p.getAudience() != null && p.getAudience().matchesRoles(roleCodes))
                .toList();
        if (applicable.isEmpty()) {
            return List.of();
        }

        long nowMs = System.currentTimeMillis();
        List<PolicyVersion> cacheMisses = new ArrayList<>();
        List<PolicyVersion> cachedPending = new ArrayList<>();

        for (PolicyVersion policy : applicable) {
            String key = consentCacheKey(userId, policy.getId());
            CachedBoolean cached = userConsentCache.get(key);
            if (cached != null && cached.expiresAtMillis() > nowMs) {
                if (!cached.value()) {
                    cachedPending.add(policy);
                }
            } else {
                cacheMisses.add(policy);
            }
        }

        if (cacheMisses.isEmpty() && cachedPending.isEmpty()) {
            return List.of();
        }

        List<UserPolicyAcceptance> allUserAcceptances = acceptanceRepository.findAllByUserIdWithPolicyVersion(userId);
        List<PolicyAcceptanceStatusResponse> pendingResponses = new ArrayList<>();

        if (userConsentCache.size() > MAX_USER_CONSENT_CACHE_ENTRIES) {
            userConsentCache.clear();
        }

        for (PolicyVersion policy : applicable) {
            List<UserPolicyAcceptance> scopeHistory = allUserAcceptances.stream()
                    .filter(a -> matchesScope(a.getPolicyVersion(), policy))
                    .toList();
            PolicyAcceptanceStatusResponse status = buildAcceptanceStatus(policy, scopeHistory);
            boolean satisfied = !status.requiresAcceptance();
            userConsentCache.put(
                    consentCacheKey(userId, policy.getId()),
                    new CachedBoolean(satisfied, nowMs + CACHE_TTL_MS)
            );
            if (!satisfied) {
                pendingResponses.add(status);
            }
        }

        return pendingResponses;
    }

    @Override
    @Transactional
    public PolicyAcceptanceStatusResponse acceptCurrentPolicy(UUID userId, AcceptPolicyRequest request) {
        if (request == null || !Boolean.TRUE.equals(request.accepted())) {
            throw new InvalidRequestFieldException(
                    "accepted",
                    "Bạn phải đọc và xác nhận đồng ý với chính sách hiện hành của SecondLife."
            );
        }
        if (request.policyVersionId() == null) {
            throw new InvalidRequestFieldException(
                    "policyVersionId",
                    "Thiếu mã phiên bản chính sách cần xác nhận. Vui lòng tải lại trang và thử lại."
            );
        }

        PolicyVersion version = policyVersionRepository.findById(request.policyVersionId())
                .orElseThrow(() -> new ConflictException(
                        "Phiên bản chính sách không tồn tại hoặc đã bị thay thế. Vui lòng tải lại nội dung hiện hành."
                ));

        if (version.getStatus() != PolicyVersionStatus.ACTIVE) {
            Optional<PolicyVersion> newerActive = policyVersionRepository.findByPolicyTypeAndAudienceAndLanguageAndStatus(
                    version.getPolicyType(),
                    version.getAudience(),
                    version.getLanguage(),
                    PolicyVersionStatus.ACTIVE
            );
            if (newerActive.isPresent()) {
                throw new ConflictException(
                        "Chính sách đã được cập nhật lên phiên bản mới (" + newerActive.get().getVersion()
                                + "). Vui lòng tải lại nội dung và xác nhận phiên bản hiện hành."
                );
            }
            throw new ConflictException("Phiên bản chính sách này không còn ở trạng thái đang áp dụng.");
        }

        User user = userRepository.findByIdWithAuthorities(userId)
                .or(() -> userRepository.findById(userId))
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (version.getAudience() != null && version.getAudience() != PolicyAudience.ALL_USERS) {
            Set<String> userRoles = extractRoleCodes(user);
            if (!version.getAudience().matchesRoles(userRoles)) {
                throw new ForbiddenException("Bạn không thuộc đối tượng áp dụng của chính sách này.");
            }
        }

        PolicyAcceptanceSource source = PolicyAcceptanceSource.fromNullable(request.source());
        PolicyAcceptanceContext context = PolicyAcceptanceContext.fromNullable(
                request.context(),
                PolicyAcceptanceContext.POLICY_UPDATE
        );
        recordAcceptance(user, version, source, context, request.locale());

        List<UserPolicyAcceptance> history = findUserHistoryForScope(
                userId, version.getPolicyType(), version.getAudience(), version.getLanguage()
        );
        return buildAcceptanceStatus(version, history);
    }

    // ======================== ADMIN LIFECYCLE METHODS ========================

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PolicyVersionSummaryResponse> listAdminVersions(
            PolicyType type,
            PolicyAudience audience,
            String language,
            PolicyVersionStatus status,
            String search,
            Pageable pageable
    ) {
        Pageable safePageable = PageableUtils.sanitize(
                pageable,
                ADMIN_VERSION_SORT_FIELDS,
                Sort.by(Sort.Direction.DESC, "updatedAt")
        );

        Specification<PolicyVersion> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (type != null) {
                predicates.add(cb.equal(root.get("policyType"), type));
            }
            if (audience != null) {
                predicates.add(cb.equal(root.get("audience"), audience));
            }
            if (language != null && !language.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("language")), normalizeLanguage(language)));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("version")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("changeSummary"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<PolicyVersionSummaryResponse> page = policyVersionRepository.findAll(spec, safePageable)
                .map(this::toSummary);
        return PageResponse.from(page);
    }

    @Override
    @Transactional(readOnly = true)
    public PolicyVersionResponse getAdminVersion(UUID id) {
        PolicyVersion version = policyVersionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách"));
        return toResponse(version);
    }

    @Override
    @Transactional
    public PolicyVersionResponse createDraft(UUID adminId, CreatePolicyDraftRequest request) {
        if (request == null) {
            throw new InvalidRequestFieldException("request", "Dữ liệu tạo bản nháp không hợp lệ");
        }

        PolicyVersion source = null;
        if (request.cloneFromVersionId() != null) {
            source = policyVersionRepository.findById(request.cloneFromVersionId())
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách gốc để nhân bản"));
        }

        PolicyType type = request.policyType() != null
                ? request.policyType()
                : (source != null ? source.getPolicyType() : PolicyType.TERMS_OF_SERVICE);
        PolicyAudience audience = request.audience() != null
                ? request.audience()
                : (source != null ? source.getAudience() : PolicyAudience.ALL_USERS);
        String language = request.language() != null && !request.language().isBlank()
                ? normalizeLanguage(request.language())
                : (source != null ? normalizeLanguage(source.getLanguage()) : DEFAULT_LANGUAGE);

        String title = request.title() != null && !request.title().isBlank()
                ? request.title().trim()
                : (source != null ? source.getTitle() : null);
        if (title == null || title.isBlank()) {
            throw new InvalidRequestFieldException("title", "Tiêu đề chính sách không được để trống");
        }

        String content = request.contentMarkdown() != null && !request.contentMarkdown().isBlank()
                ? request.contentMarkdown().trim()
                : (source != null ? source.getContentMarkdown() : null);
        validatePolicyContent(content);

        boolean mandatoryAcceptance = request.mandatoryAcceptance() != null
                ? request.mandatoryAcceptance()
                : (source == null || source.isMandatoryAcceptance());
        boolean requiresReacceptance = request.requiresReacceptance() != null
                ? request.requiresReacceptance()
                : (source != null ? source.isRequiresReacceptance() : mandatoryAcceptance);
        validateAcceptanceFlags(mandatoryAcceptance, requiresReacceptance);

        String versionStr;
        if (request.version() != null && !request.version().isBlank()) {
            versionStr = request.version().trim();
            if (policyVersionRepository.existsByPolicyTypeAndAudienceAndLanguageAndVersion(type, audience, language, versionStr)) {
                throw new ConflictException("Phiên bản chính sách " + versionStr + " đã tồn tại trong phạm vi này.");
            }
        } else {
            versionStr = suggestNextVersion(type, audience, language, source != null ? source.getVersion() : null);
        }

        Instant now = Instant.now();
        PolicyVersion draft = new PolicyVersion();
        draft.setId(UUID.randomUUID());
        draft.setPolicyType(type);
        draft.setAudience(audience);
        draft.setLanguage(language);
        draft.setTitle(title);
        draft.setVersion(versionStr);
        draft.setContentMarkdown(content);
        draft.setContentHash(sha256Hex(content));
        draft.setStatus(PolicyVersionStatus.DRAFT);
        draft.setMandatoryAcceptance(mandatoryAcceptance);
        draft.setRequiresReacceptance(requiresReacceptance);
        draft.setChangeSummary(request.changeSummary() != null ? request.changeSummary().trim() : null);
        draft.setEffectiveAt(request.effectiveAt());
        draft.setCreatedBy(adminId);
        draft.setUpdatedBy(adminId);
        draft.setLockVersion(0L);
        draft.setCreatedAt(now);
        draft.setUpdatedAt(now);

        PolicyVersion saved = policyVersionRepository.save(draft);

        PolicyAuditAction action = source != null ? PolicyAuditAction.CLONE_FROM_VERSION : PolicyAuditAction.CREATE_DRAFT;
        String oldMeta = source != null ? buildMetadataSnapshot(source) : null;
        String reason = source != null ? "Cloned from version " + source.getVersion() + " (" + source.getId() + ")" : null;
        recordAudit(saved, action, adminId, oldMeta, buildMetadataSnapshot(saved), reason);

        return toResponse(saved);
    }

    @Override
    @Transactional
    public PolicyVersionResponse updateDraft(UUID adminId, UUID id, UpdatePolicyDraftRequest request) {
        if (request == null) {
            throw new InvalidRequestFieldException("request", "Dữ liệu cập nhật bản nháp không hợp lệ");
        }
        PolicyVersion draft = policyVersionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách"));

        if (draft.getStatus() != PolicyVersionStatus.DRAFT) {
            throw new ConflictException("Chỉ có thể chỉnh sửa phiên bản chính sách ở trạng thái DRAFT.");
        }
        if (request.lockVersion() != null && !Objects.equals(draft.getLockVersion(), request.lockVersion())) {
            throw new ConflictException(
                    "Phiên bản chính sách đã bị chỉnh sửa bởi người khác (lockVersion hiện tại: "
                            + draft.getLockVersion() + "). Vui lòng tải lại trước khi lưu."
            );
        }

        String oldMeta = buildMetadataSnapshot(draft);

        PolicyAudience nextAudience = request.audience() != null ? request.audience() : draft.getAudience();
        String nextLanguage = request.language() != null && !request.language().isBlank()
                ? normalizeLanguage(request.language())
                : draft.getLanguage();
        String nextVersion = request.version() != null && !request.version().isBlank()
                ? request.version().trim()
                : draft.getVersion();
        String nextTitle = request.title() != null ? request.title().trim() : draft.getTitle();
        if (nextTitle == null || nextTitle.isBlank()) {
            throw new InvalidRequestFieldException("title", "Tiêu đề chính sách không được để trống");
        }
        String nextContent = request.contentMarkdown() != null ? request.contentMarkdown().trim() : draft.getContentMarkdown();
        validatePolicyContent(nextContent);

        boolean nextMandatory = request.mandatoryAcceptance() != null
                ? request.mandatoryAcceptance()
                : draft.isMandatoryAcceptance();
        boolean nextRequiresReacceptance = request.requiresReacceptance() != null
                ? request.requiresReacceptance()
                : draft.isRequiresReacceptance();
        validateAcceptanceFlags(nextMandatory, nextRequiresReacceptance);

        if (policyVersionRepository.existsByPolicyTypeAndAudienceAndLanguageAndVersionAndIdNot(
                draft.getPolicyType(), nextAudience, nextLanguage, nextVersion, draft.getId())) {
            throw new ConflictException("Phiên bản chính sách " + nextVersion + " đã tồn tại trong phạm vi này.");
        }

        draft.setAudience(nextAudience);
        draft.setLanguage(nextLanguage);
        draft.setVersion(nextVersion);
        draft.setTitle(nextTitle);
        draft.setContentMarkdown(nextContent);
        draft.setContentHash(sha256Hex(nextContent));
        draft.setMandatoryAcceptance(nextMandatory);
        draft.setRequiresReacceptance(nextRequiresReacceptance);
        if (request.effectiveAt() != null) {
            draft.setEffectiveAt(request.effectiveAt());
        }
        if (request.changeSummary() != null) {
            draft.setChangeSummary(request.changeSummary().trim());
        }
        draft.setUpdatedBy(adminId);
        draft.setUpdatedAt(Instant.now());

        PolicyVersion saved;
        try {
            saved = policyVersionRepository.save(draft);
        } catch (ObjectOptimisticLockingFailureException ex) {
            throw new ConflictException("Phiên bản chính sách đã bị chỉnh sửa đồng thời. Vui lòng tải lại.");
        }

        recordAudit(saved, PolicyAuditAction.UPDATE_DRAFT, adminId, oldMeta, buildMetadataSnapshot(saved), null);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void deleteDraft(UUID adminId, UUID id) {
        PolicyVersion draft = policyVersionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách"));
        if (draft.getStatus() != PolicyVersionStatus.DRAFT) {
            throw new ConflictException("Không thể xóa phiên bản chính sách không ở trạng thái DRAFT.");
        }
        recordAudit(draft, PolicyAuditAction.DELETE_DRAFT, adminId, buildMetadataSnapshot(draft), null, "Draft deleted by admin");
        policyVersionRepository.delete(draft);
    }

    @Override
    @Transactional
    public PolicyVersionResponse scheduleDraft(UUID adminId, UUID id, SchedulePolicyVersionRequest request) {
        if (request == null || request.effectiveAt() == null) {
            throw new InvalidRequestFieldException("effectiveAt", "Thời điểm có hiệu lực là bắt buộc khi lên lịch công bố.");
        }
        Instant now = Instant.now();
        if (!request.effectiveAt().isAfter(now)) {
            throw new InvalidRequestFieldException("effectiveAt", "Thời điểm lên lịch công bố phải ở trong tương lai.");
        }

        PolicyVersion version = policyVersionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách"));
        if (version.getStatus() != PolicyVersionStatus.DRAFT) {
            throw new ConflictException("Chỉ có thể lên lịch công bố cho phiên bản ở trạng thái DRAFT.");
        }

        String oldMeta = buildMetadataSnapshot(version);
        version.setStatus(PolicyVersionStatus.SCHEDULED);
        version.setEffectiveAt(request.effectiveAt());
        version.setScheduledBy(adminId);
        version.setScheduledAt(now);
        version.setUpdatedBy(adminId);
        version.setUpdatedAt(now);

        PolicyVersion saved = policyVersionRepository.save(version);
        recordAudit(saved, PolicyAuditAction.SCHEDULE, adminId, oldMeta, buildMetadataSnapshot(saved), request.reason());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public PolicyVersionResponse cancelSchedule(UUID adminId, UUID id, String reason) {
        PolicyVersion version = policyVersionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách"));
        if (version.getStatus() != PolicyVersionStatus.SCHEDULED) {
            throw new ConflictException("Chỉ có thể hủy lịch cho phiên bản ở trạng thái SCHEDULED.");
        }

        String oldMeta = buildMetadataSnapshot(version);
        version.setStatus(PolicyVersionStatus.DRAFT);
        version.setScheduledBy(null);
        version.setScheduledAt(null);
        version.setUpdatedBy(adminId);
        version.setUpdatedAt(Instant.now());

        PolicyVersion saved = policyVersionRepository.save(version);
        recordAudit(saved, PolicyAuditAction.CANCEL_SCHEDULE, adminId, oldMeta, buildMetadataSnapshot(saved), reason);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public PolicyVersionResponse publishVersion(UUID adminId, UUID id, PolicyLifecycleActionRequest request) {
        PolicyVersion version = policyVersionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách"));
        if (version.getStatus() != PolicyVersionStatus.DRAFT && version.getStatus() != PolicyVersionStatus.SCHEDULED) {
            throw new ConflictException("Chỉ có thể công bố phiên bản ở trạng thái DRAFT hoặc SCHEDULED.");
        }

        Instant now = Instant.now();
        supersedeCurrentActive(version.getPolicyType(), version.getAudience(), version.getLanguage(), adminId, now,
                "Superseded by version " + version.getVersion());

        String oldMeta = buildMetadataSnapshot(version);
        version.setStatus(PolicyVersionStatus.ACTIVE);
        version.setPublishedBy(adminId);
        version.setPublishedAt(now);
        version.setEffectiveAt(request != null && request.effectiveAt() != null ? request.effectiveAt() : now);
        version.setUpdatedBy(adminId);
        version.setUpdatedAt(now);

        PolicyVersion saved = policyVersionRepository.save(version);
        recordAudit(
                saved,
                PolicyAuditAction.PUBLISH,
                adminId,
                oldMeta,
                buildMetadataSnapshot(saved),
                request != null ? request.reason() : null
        );
        evictAllCaches();
        log.info("Published policy version {} ({}, {}, {}) id={}",
                saved.getVersion(), saved.getPolicyType(), saved.getAudience(), saved.getLanguage(), saved.getId());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public PolicyVersionResponse archiveVersion(UUID adminId, UUID id, String reason) {
        PolicyVersion version = policyVersionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách"));
        if (version.getStatus() != PolicyVersionStatus.ACTIVE && version.getStatus() != PolicyVersionStatus.SCHEDULED) {
            throw new ConflictException("Chỉ có thể lưu trữ phiên bản ở trạng thái ACTIVE hoặc SCHEDULED.");
        }

        if (version.getStatus() == PolicyVersionStatus.ACTIVE
                && version.getPolicyType() == PolicyType.TERMS_OF_SERVICE
                && version.getAudience() == PolicyAudience.ALL_USERS
                && DEFAULT_LANGUAGE.equalsIgnoreCase(version.getLanguage())) {
            throw new ConflictException(
                    "Không thể lưu trữ phiên bản Điều khoản sử dụng chung (TERMS_OF_SERVICE / ALL_USERS / vi) đang hoạt động duy nhất. "
                            + "Vui lòng công bố phiên bản mới để thay thế."
            );
        }

        Instant now = Instant.now();
        String oldMeta = buildMetadataSnapshot(version);
        version.setStatus(PolicyVersionStatus.ARCHIVED);
        version.setArchivedBy(adminId);
        version.setArchivedAt(now);
        version.setUpdatedBy(adminId);
        version.setUpdatedAt(now);

        PolicyVersion saved = policyVersionRepository.save(version);
        recordAudit(saved, PolicyAuditAction.ARCHIVE, adminId, oldMeta, buildMetadataSnapshot(saved), reason);
        evictAllCaches();
        return toResponse(saved);
    }

    @Override
    @Transactional
    public PolicyVersionResponse publishNewVersion(PublishPolicyVersionRequest request) {
        return publishNewVersion(null, request);
    }

    @Override
    @Transactional
    public PolicyVersionResponse publishNewVersion(UUID adminId, PublishPolicyVersionRequest request) {
        PolicyType type = request.policyType() != null ? request.policyType() : PolicyType.TERMS_OF_SERVICE;
        PolicyAudience audience = request.audience() != null ? request.audience() : PolicyAudience.ALL_USERS;
        String language = normalizeLanguage(request.language());
        String normalizedVersion = request.version().trim();
        String normalizedTitle = request.title().trim();
        String content = request.contentMarkdown().trim();

        validatePolicyContent(content);
        boolean mandatoryAcceptance = request.mandatoryAcceptance() == null || request.mandatoryAcceptance();
        boolean requiresReacceptance = request.requiresReacceptance() == null ? mandatoryAcceptance : request.requiresReacceptance();
        validateAcceptanceFlags(mandatoryAcceptance, requiresReacceptance);

        if (policyVersionRepository.existsByPolicyTypeAndAudienceAndLanguageAndVersion(type, audience, language, normalizedVersion)) {
            throw new ConflictException("Phiên bản chính sách " + normalizedVersion + " đã tồn tại.");
        }

        Instant now = Instant.now();
        supersedeCurrentActive(type, audience, language, adminId, now, "Superseded by direct publish " + normalizedVersion);

        PolicyVersion created = new PolicyVersion();
        created.setId(UUID.randomUUID());
        created.setPolicyType(type);
        created.setAudience(audience);
        created.setLanguage(language);
        created.setTitle(normalizedTitle);
        created.setVersion(normalizedVersion);
        created.setContentMarkdown(content);
        created.setContentHash(sha256Hex(content));
        created.setStatus(PolicyVersionStatus.ACTIVE);
        created.setMandatoryAcceptance(mandatoryAcceptance);
        created.setRequiresReacceptance(requiresReacceptance);
        created.setChangeSummary(request.changeSummary() != null ? request.changeSummary().trim() : null);
        created.setPublishedAt(now);
        created.setEffectiveAt(request.effectiveAt());
        created.setCreatedBy(adminId);
        created.setUpdatedBy(adminId);
        created.setPublishedBy(adminId);
        created.setLockVersion(0L);
        created.setCreatedAt(now);
        created.setUpdatedAt(now);

        PolicyVersion saved = policyVersionRepository.save(created);
        recordAudit(saved, PolicyAuditAction.PUBLISH, adminId, null, buildMetadataSnapshot(saved), "Direct publish");
        evictAllCaches();
        log.info("Published new {} policy version {} ({}, {}) id={}", type, normalizedVersion, audience, language, saved.getId());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public int activateDueScheduledVersions() {
        Instant now = Instant.now();
        List<PolicyVersion> dueVersions = policyVersionRepository.findDueScheduledVersionsForUpdate(now);
        if (dueVersions.isEmpty()) {
            return 0;
        }

        int activated = 0;
        for (PolicyVersion version : dueVersions) {
            if (version.getStatus() != PolicyVersionStatus.SCHEDULED) {
                continue;
            }
            UUID actorId = version.getScheduledBy();
            supersedeCurrentActive(
                    version.getPolicyType(),
                    version.getAudience(),
                    version.getLanguage(),
                    actorId,
                    now,
                    "Auto-superseded by scheduled version " + version.getVersion()
            );

            String oldMeta = buildMetadataSnapshot(version);
            version.setStatus(PolicyVersionStatus.ACTIVE);
            version.setPublishedAt(now);
            version.setPublishedBy(actorId);
            version.setUpdatedAt(now);

            PolicyVersion saved = policyVersionRepository.save(version);
            recordAudit(saved, PolicyAuditAction.AUTO_PUBLISH, actorId, oldMeta, buildMetadataSnapshot(saved),
                    "Auto-published at scheduled effectiveAt=" + saved.getEffectiveAt());
            activated++;
            log.info("Auto-published scheduled policy {} v{} ({}, {}) id={}",
                    saved.getPolicyType(), saved.getVersion(), saved.getAudience(), saved.getLanguage(), saved.getId());
        }

        if (activated > 0) {
            evictAllCaches();
        }
        return activated;
    }

    @Override
    @Transactional(readOnly = true)
    public PolicyVersionCompareResponse compareVersions(UUID fromVersionId, UUID toVersionId) {
        PolicyVersion fromVersion = policyVersionRepository.findById(fromVersionId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách gốc để so sánh"));
        PolicyVersion toVersion = policyVersionRepository.findById(toVersionId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách đích để so sánh"));

        List<String> oldLines = splitLines(fromVersion.getContentMarkdown());
        List<String> newLines = splitLines(toVersion.getContentMarkdown());
        List<PolicyVersionCompareResponse.DiffLine> diffLines = computeLineDiff(oldLines, newLines);

        int added = 0;
        int removed = 0;
        int unchanged = 0;
        for (PolicyVersionCompareResponse.DiffLine line : diffLines) {
            switch (line.type()) {
                case "ADDED" -> added++;
                case "REMOVED" -> removed++;
                default -> unchanged++;
            }
        }

        return new PolicyVersionCompareResponse(
                toSummary(fromVersion),
                toSummary(toVersion),
                added,
                removed,
                unchanged,
                diffLines
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PolicyConsentStatsResponse getConsentStats(UUID versionId) {
        PolicyVersion version = policyVersionRepository.findById(versionId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách"));

        PolicyAudience audience = version.getAudience() != null ? version.getAudience() : PolicyAudience.ALL_USERS;
        List<User> eligibleUsers = userRepository.findActiveUsersByRoleCodes(audience.targetRoleCodes());
        long eligibleCount = eligibleUsers.size();

        Map<String, Long> acceptedByRole = new TreeMap<>();
        Map<String, Long> acceptedBySource = new TreeMap<>();

        if (eligibleUsers.isEmpty()) {
            return new PolicyConsentStatsResponse(
                    version.getId(),
                    version.getPolicyType(),
                    audience,
                    version.getLanguage(),
                    version.getVersion(),
                    version.getStatus(),
                    0L,
                    0L,
                    0L,
                    0L,
                    0.0,
                    acceptedByRole,
                    acceptedBySource
            );
        }

        List<UUID> eligibleIds = eligibleUsers.stream().map(User::getId).toList();
        List<UserPolicyAcceptance> scopeHistory = acceptanceRepository.findHistoryByUserIdsAndScope(
                eligibleIds, version.getPolicyType(), audience, version.getLanguage()
        );
        Map<UUID, List<UserPolicyAcceptance>> historyByUser = scopeHistory.stream()
                .collect(Collectors.groupingBy(a -> a.getUser().getId()));

        long acceptedCount = 0;
        long pendingCount = 0;
        long reacceptanceNeededCount = 0;

        for (User user : eligibleUsers) {
            List<UserPolicyAcceptance> userHistory = historyByUser.getOrDefault(user.getId(), List.of());
            UserPolicyAcceptance currentAcc = userHistory.stream()
                    .filter(a -> a.getPolicyVersion().getId().equals(version.getId()))
                    .findFirst()
                    .orElse(null);

            if (currentAcc != null) {
                acceptedCount++;
                for (String role : extractRoleCodes(user)) {
                    if (audience.targetRoleCodes().contains(role)) {
                        acceptedByRole.merge(role, 1L, Long::sum);
                    }
                }
                String sourceName = currentAcc.getSource() != null ? currentAcc.getSource().name() : PolicyAcceptanceSource.API.name();
                acceptedBySource.merge(sourceName, 1L, Long::sum);
            } else {
                boolean hasPrior = !userHistory.isEmpty();
                if (hasPrior) {
                    if (version.isRequiresReacceptance()) {
                        reacceptanceNeededCount++;
                        pendingCount++;
                    }
                } else {
                    pendingCount++;
                }
            }
        }

        double completionPercentage = Math.round((acceptedCount * 10000.0) / eligibleCount) / 100.0;

        return new PolicyConsentStatsResponse(
                version.getId(),
                version.getPolicyType(),
                audience,
                version.getLanguage(),
                version.getVersion(),
                version.getStatus(),
                eligibleCount,
                acceptedCount,
                pendingCount,
                reacceptanceNeededCount,
                completionPercentage,
                acceptedByRole,
                acceptedBySource
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PolicyUserAcceptanceItemResponse> getUserAcceptances(
            UUID versionId,
            String statusFilter,
            String roleFilter,
            String search,
            Pageable pageable
    ) {
        PolicyVersion version = policyVersionRepository.findById(versionId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản chính sách"));

        PolicyAudience audience = version.getAudience() != null ? version.getAudience() : PolicyAudience.ALL_USERS;
        List<User> eligibleUsers = userRepository.findActiveUsersByRoleCodes(audience.targetRoleCodes());
        if (eligibleUsers.isEmpty()) {
            return PageResponse.from(Page.empty(pageable != null ? pageable : Pageable.ofSize(20)));
        }

        List<UUID> eligibleIds = eligibleUsers.stream().map(User::getId).toList();
        List<UserPolicyAcceptance> scopeHistory = acceptanceRepository.findHistoryByUserIdsAndScope(
                eligibleIds, version.getPolicyType(), audience, version.getLanguage()
        );
        Map<UUID, List<UserPolicyAcceptance>> historyByUser = scopeHistory.stream()
                .collect(Collectors.groupingBy(a -> a.getUser().getId()));

        String normalizedStatus = statusFilter != null && !statusFilter.isBlank()
                ? statusFilter.trim().toUpperCase(Locale.ROOT) : null;
        String normalizedRole = roleFilter != null && !roleFilter.isBlank()
                ? roleFilter.trim().toUpperCase(Locale.ROOT) : null;
        String normalizedSearch = search != null && !search.isBlank()
                ? search.trim().toLowerCase(Locale.ROOT) : null;

        List<PolicyUserAcceptanceItemResponse> filtered = new ArrayList<>();
        for (User user : eligibleUsers) {
            List<String> roles = extractRoleCodes(user).stream().sorted().toList();
            if (normalizedRole != null && !roles.contains(normalizedRole)) {
                continue;
            }

            List<UserPolicyAcceptance> userHistory = historyByUser.getOrDefault(user.getId(), List.of());
            UserPolicyAcceptance currentAcc = userHistory.stream()
                    .filter(a -> a.getPolicyVersion().getId().equals(version.getId()))
                    .findFirst()
                    .orElse(null);
            UserPolicyAcceptance latestAcc = userHistory.isEmpty() ? null : userHistory.get(0);

            String acceptanceStatus;
            if (currentAcc != null) {
                acceptanceStatus = "ACCEPTED";
            } else if (latestAcc != null && version.isRequiresReacceptance()) {
                acceptanceStatus = "REACCEPTANCE_REQUIRED";
            } else if (latestAcc != null) {
                acceptanceStatus = "ACCEPTED";
            } else {
                acceptanceStatus = "PENDING";
            }

            if (normalizedStatus != null && !normalizedStatus.equals(acceptanceStatus)) {
                continue;
            }

            String displayName = (user.getProfile() != null && user.getProfile().getFullName() != null
                    && !user.getProfile().getFullName().isBlank())
                    ? user.getProfile().getFullName()
                    : "User " + user.getId().toString().substring(0, 8);

            if (normalizedSearch != null) {
                boolean nameMatch = displayName.toLowerCase(Locale.ROOT).contains(normalizedSearch);
                boolean idMatch = user.getId().toString().toLowerCase(Locale.ROOT).contains(normalizedSearch);
                if (!nameMatch && !idMatch) {
                    continue;
                }
            }

            UserPolicyAcceptance refAcc = currentAcc != null ? currentAcc : latestAcc;
            filtered.add(new PolicyUserAcceptanceItemResponse(
                    user.getId(),
                    displayName,
                    roles,
                    version.getVersion(),
                    acceptanceStatus,
                    currentAcc != null ? currentAcc.getFirstAcceptedAt() : null,
                    currentAcc != null ? currentAcc.getLastConfirmedAt() : null,
                    refAcc != null ? refAcc.getSource() : null,
                    refAcc != null ? refAcc.getContext() : null,
                    latestAcc != null ? latestAcc.getPolicyVersion().getVersion() : null
            ));
        }

        int pageNumber = pageable != null ? Math.max(0, pageable.getPageNumber()) : 0;
        int pageSize = pageable != null && pageable.getPageSize() > 0 ? pageable.getPageSize() : 20;
        int start = Math.min(pageNumber * pageSize, filtered.size());
        int end = Math.min(start + pageSize, filtered.size());
        List<PolicyUserAcceptanceItemResponse> slice = filtered.subList(start, end);

        Pageable effectivePageable = pageable != null ? pageable : Pageable.ofSize(pageSize);
        return PageResponse.from(new PageImpl<>(slice, effectivePageable, filtered.size()));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PolicyVersionAuditResponse> listAudits(UUID versionId, Pageable pageable) {
        Pageable safePageable = PageableUtils.sanitize(
                pageable,
                AUDIT_SORT_FIELDS,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        Page<PolicyVersionAudit> page = versionId != null
                ? auditRepository.findByPolicyVersionIdOrderByCreatedAtDesc(versionId, safePageable)
                : auditRepository.findAllByOrderByCreatedAtDesc(safePageable);

        return PageResponse.from(page.map(a -> new PolicyVersionAuditResponse(
                a.getId(),
                a.getPolicyVersionId(),
                a.getPolicyType(),
                a.getVersion(),
                a.getAction(),
                a.getActorId(),
                a.getOldMetadata(),
                a.getNewMetadata(),
                a.getReason(),
                a.getCreatedAt()
        )));
    }

    // ======================== INITIAL BOOTSTRAP SEEDING ========================

    @Override
    @Transactional
    public void ensureInitialTermsSeeded() {
        if (policyVersionRepository.existsByPolicyType(PolicyType.TERMS_OF_SERVICE)) {
            return;
        }
        String markdown = loadInitialTermsMarkdown();
        Instant now = Instant.now();

        PolicyVersion initial = new PolicyVersion();
        initial.setPolicyType(PolicyType.TERMS_OF_SERVICE);
        initial.setAudience(PolicyAudience.ALL_USERS);
        initial.setLanguage(DEFAULT_LANGUAGE);
        initial.setTitle(INITIAL_TOS_TITLE);
        initial.setVersion(INITIAL_TOS_VERSION);
        initial.setContentMarkdown(markdown);
        initial.setContentHash(sha256Hex(markdown));
        initial.setStatus(PolicyVersionStatus.ACTIVE);
        initial.setRequiresReacceptance(true);
        initial.setMandatoryAcceptance(true);
        initial.setPublishedAt(now);
        // Never fabricate an unconfirmed effective date; Admins can publish/confirm effectiveAt officially.
        initial.setEffectiveAt(null);
        initial.setCreatedAt(now);
        initial.setUpdatedAt(now);

        try {
            policyVersionRepository.saveAndFlush(initial);
            evictAllCaches();
            log.info("Seeded initial TERMS_OF_SERVICE policy version {} (hash={})", INITIAL_TOS_VERSION, initial.getContentHash());
        } catch (DataIntegrityViolationException ex) {
            log.info("Initial TERMS_OF_SERVICE policy already seeded by another instance");
        }
    }

    // ======================== INTERNAL HELPERS ========================

    private PolicyVersion requireActivePolicy(PolicyType type, PolicyAudience audience, String language) {
        return policyVersionRepository
                .findByPolicyTypeAndAudienceAndLanguageAndStatus(type, audience, language, PolicyVersionStatus.ACTIVE)
                .or(() -> {
                    if (audience == PolicyAudience.ALL_USERS && DEFAULT_LANGUAGE.equals(language)) {
                        return policyVersionRepository.findByPolicyTypeAndStatus(type, PolicyVersionStatus.ACTIVE);
                    }
                    return Optional.empty();
                })
                .orElseThrow(() -> new NotFoundException("Chưa có phiên bản chính sách đang áp dụng cho loại " + type));
    }

    private List<UserPolicyAcceptance> findUserHistoryForScope(
            UUID userId,
            PolicyType type,
            PolicyAudience audience,
            String language
    ) {
        List<UserPolicyAcceptance> scoped = acceptanceRepository.findHistoryByUserIdAndScope(userId, type, audience, language);
        if (!scoped.isEmpty()) {
            return scoped;
        }
        if (audience == PolicyAudience.ALL_USERS && DEFAULT_LANGUAGE.equals(language)) {
            return acceptanceRepository.findHistoryByUserIdAndPolicyType(userId, type);
        }
        return scoped;
    }

    private PolicyAcceptanceStatusResponse buildAcceptanceStatus(PolicyVersion active, List<UserPolicyAcceptance> history) {
        UserPolicyAcceptance currentAcceptance = history.stream()
                .filter(a -> a.getPolicyVersion().getId().equals(active.getId()))
                .findFirst()
                .orElse(null);

        UserPolicyAcceptance latestAcceptance = history.isEmpty() ? null : history.get(0);
        boolean acceptedCurrent = currentAcceptance != null;
        boolean requiresAcceptance = active.isMandatoryAcceptance()
                && !acceptedCurrent
                && (active.isRequiresReacceptance() || latestAcceptance == null);

        return new PolicyAcceptanceStatusResponse(
                active.getPolicyType(),
                active.getAudience() != null ? active.getAudience() : PolicyAudience.ALL_USERS,
                active.getLanguage() != null ? active.getLanguage() : DEFAULT_LANGUAGE,
                active.getId(),
                active.getVersion(),
                active.getTitle(),
                active.getChangeSummary(),
                active.isMandatoryAcceptance(),
                active.isRequiresReacceptance(),
                active.getPublishedAt(),
                active.getEffectiveAt(),
                requiresAcceptance,
                acceptedCurrent,
                currentAcceptance != null ? currentAcceptance.getFirstAcceptedAt() : null,
                currentAcceptance != null ? currentAcceptance.getLastConfirmedAt() : null,
                latestAcceptance != null ? latestAcceptance.getPolicyVersion().getVersion() : null,
                latestAcceptance != null ? latestAcceptance.getFirstAcceptedAt() : null
        );
    }

    private void supersedeCurrentActive(
            PolicyType type,
            PolicyAudience audience,
            String language,
            UUID adminId,
            Instant now,
            String reason
    ) {
        Optional<PolicyVersion> existingActiveOpt = policyVersionRepository
                .findByPolicyTypeAndAudienceAndLanguageAndStatus(type, audience, language, PolicyVersionStatus.ACTIVE);
        if (existingActiveOpt.isEmpty() && audience == PolicyAudience.ALL_USERS && DEFAULT_LANGUAGE.equals(language)) {
            existingActiveOpt = policyVersionRepository.findByPolicyTypeAndStatus(type, PolicyVersionStatus.ACTIVE);
        }
        existingActiveOpt.ifPresent(existingActive -> {
            String oldMeta = buildMetadataSnapshot(existingActive);
            existingActive.setStatus(PolicyVersionStatus.SUPERSEDED);
            existingActive.setUpdatedBy(adminId);
            existingActive.setUpdatedAt(now);
            policyVersionRepository.saveAndFlush(existingActive);
            recordAudit(existingActive, PolicyAuditAction.SUPERSEDE, adminId, oldMeta, buildMetadataSnapshot(existingActive), reason);
        });
    }

    private void recordAudit(
            PolicyVersion version,
            PolicyAuditAction action,
            UUID actorId,
            String oldMetadata,
            String newMetadata,
            String reason
    ) {
        if (auditRepository == null) {
            return;
        }
        PolicyVersionAudit audit = new PolicyVersionAudit();
        audit.setId(UUID.randomUUID());
        audit.setPolicyVersionId(version.getId());
        audit.setPolicyType(version.getPolicyType());
        audit.setVersion(version.getVersion());
        audit.setAction(action);
        audit.setActorId(actorId);
        audit.setOldMetadata(oldMetadata);
        audit.setNewMetadata(newMetadata);
        audit.setReason(reason);
        audit.setCreatedAt(Instant.now());
        auditRepository.save(audit);
    }

    private String buildMetadataSnapshot(PolicyVersion v) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("status", v.getStatus() != null ? v.getStatus().name() : null);
        meta.put("audience", v.getAudience() != null ? v.getAudience().name() : null);
        meta.put("language", v.getLanguage());
        meta.put("version", v.getVersion());
        meta.put("title", v.getTitle());
        meta.put("contentHash", v.getContentHash());
        meta.put("mandatoryAcceptance", v.isMandatoryAcceptance());
        meta.put("requiresReacceptance", v.isRequiresReacceptance());
        meta.put("effectiveAt", v.getEffectiveAt() != null ? v.getEffectiveAt().toString() : null);
        meta.put("publishedAt", v.getPublishedAt() != null ? v.getPublishedAt().toString() : null);
        return meta.toString();
    }

    private void validatePolicyContent(String contentMarkdown) {
        if (contentMarkdown == null || contentMarkdown.isBlank()) {
            throw new InvalidRequestFieldException("contentMarkdown", "Nội dung chính sách không được để trống.");
        }
        if (UNSAFE_SCRIPT_PATTERN.matcher(contentMarkdown).find()
                || UNSAFE_JS_URI_PATTERN.matcher(contentMarkdown).find()
                || UNSAFE_EVENT_HANDLER_PATTERN.matcher(contentMarkdown).find()) {
            throw new InvalidRequestFieldException(
                    "contentMarkdown",
                    "Nội dung chính sách không được chứa mã JavaScript, thẻ <script> hoặc thuộc tính sự kiện HTML."
            );
        }
    }

    private void validateAcceptanceFlags(boolean mandatoryAcceptance, boolean requiresReacceptance) {
        if (!mandatoryAcceptance && requiresReacceptance) {
            throw new InvalidRequestFieldException(
                    "requiresReacceptance",
                    "Không thể bật yêu cầu xác nhận lại (requiresReacceptance) khi chính sách không bắt buộc đồng ý (mandatoryAcceptance=false)."
            );
        }
    }

    private String suggestNextVersion(PolicyType type, PolicyAudience audience, String language, String baseVersion) {
        List<PolicyVersion> existing = policyVersionRepository
                .findByPolicyTypeAndAudienceAndLanguageOrderByCreatedAtDesc(type, audience, language);
        Set<String> taken = existing.stream().map(PolicyVersion::getVersion).collect(Collectors.toSet());

        String seed = baseVersion;
        if (seed == null && !existing.isEmpty()) {
            seed = existing.get(0).getVersion();
        }
        if (seed == null) {
            return "1.0.0";
        }

        Matcher m = SEMVER_PATTERN.matcher(seed.trim());
        int major = 1;
        int minor = 0;
        int patch = 0;
        if (m.matches()) {
            major = Integer.parseInt(m.group(1));
            minor = Integer.parseInt(m.group(2));
            patch = Integer.parseInt(m.group(3));
        }
        // Increment minor version first; if taken, keep bumping patch
        minor++;
        patch = 0;
        String candidate = major + "." + minor + "." + patch;
        while (taken.contains(candidate)
                || policyVersionRepository.existsByPolicyTypeAndAudienceAndLanguageAndVersion(type, audience, language, candidate)) {
            patch++;
            candidate = major + "." + minor + "." + patch;
        }
        return candidate;
    }

    private List<PolicyVersion> getCachedActiveMandatoryPolicies() {
        long nowMs = System.currentTimeMillis();
        CachedActivePolicies cached = activeMandatoryCache;
        if (cached != null && cached.expiresAtMillis() > nowMs) {
            return cached.policies();
        }
        List<PolicyVersion> loaded = policyVersionRepository.findByStatus(PolicyVersionStatus.ACTIVE).stream()
                .filter(PolicyVersion::isMandatoryAcceptance)
                .toList();
        activeMandatoryCache = new CachedActivePolicies(loaded, nowMs + CACHE_TTL_MS);
        return loaded;
    }

    public void evictAllCaches() {
        activeMandatoryCache = null;
        userConsentCache.clear();
    }

    private void evictUserConsentCache(UUID userId) {
        if (userId == null) {
            return;
        }
        String prefix = userId + ":";
        userConsentCache.keySet().removeIf(k -> k.startsWith(prefix));
    }

    private static String consentCacheKey(UUID userId, UUID policyVersionId) {
        return userId + ":" + policyVersionId;
    }

    private Set<String> resolveUserRoleCodes(UUID userId) {
        User user = userRepository.findByIdWithAuthorities(userId)
                .or(() -> userRepository.findById(userId))
                .orElseThrow(() -> new NotFoundException("User not found"));
        return extractRoleCodes(user);
    }

    private static Set<String> extractRoleCodes(User user) {
        if (user == null || user.getRoles() == null) {
            return Set.of();
        }
        return user.getRoles().stream()
                .map(Role::getCode)
                .filter(Objects::nonNull)
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }

    private static String formatRolesSnapshot(User user) {
        Set<String> roles = extractRoleCodes(user);
        if (roles.isEmpty()) {
            return null;
        }
        return roles.stream().sorted().collect(Collectors.joining(","));
    }

    private static boolean matchesScope(PolicyVersion a, PolicyVersion b) {
        if (a == null || b == null) {
            return false;
        }
        PolicyAudience audA = a.getAudience() != null ? a.getAudience() : PolicyAudience.ALL_USERS;
        PolicyAudience audB = b.getAudience() != null ? b.getAudience() : PolicyAudience.ALL_USERS;
        String langA = normalizeLanguage(a.getLanguage());
        String langB = normalizeLanguage(b.getLanguage());
        return a.getPolicyType() == b.getPolicyType() && audA == audB && langA.equals(langB);
    }

    private static String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) {
            return DEFAULT_LANGUAGE;
        }
        return language.trim().toLowerCase(Locale.ROOT);
    }

    private static List<String> splitLines(String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            return List.of();
        }
        String normalized = markdown.replace("\r\n", "\n").replace("\r", "\n");
        return List.of(normalized.split("\n", -1));
    }

    private static List<PolicyVersionCompareResponse.DiffLine> computeLineDiff(List<String> oldLines, List<String> newLines) {
        int m = oldLines.size();
        int n = newLines.size();

        // Guard against extreme documents in LCS table memory
        if ((long) m * n > 4_000_000L) {
            List<PolicyVersionCompareResponse.DiffLine> fallback = new ArrayList<>(m + n);
            int max = Math.max(m, n);
            for (int i = 0; i < max; i++) {
                String oldLine = i < m ? oldLines.get(i) : null;
                String newLine = i < n ? newLines.get(i) : null;
                if (Objects.equals(oldLine, newLine)) {
                    fallback.add(new PolicyVersionCompareResponse.DiffLine("UNCHANGED", i + 1, i + 1, newLine));
                } else {
                    if (oldLine != null) {
                        fallback.add(new PolicyVersionCompareResponse.DiffLine("REMOVED", i + 1, null, oldLine));
                    }
                    if (newLine != null) {
                        fallback.add(new PolicyVersionCompareResponse.DiffLine("ADDED", null, i + 1, newLine));
                    }
                }
            }
            return fallback;
        }

        int[][] dp = new int[m + 1][n + 1];
        for (int i = m - 1; i >= 0; i--) {
            for (int j = n - 1; j >= 0; j--) {
                if (oldLines.get(i).equals(newLines.get(j))) {
                    dp[i][j] = dp[i + 1][j + 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
        }

        List<PolicyVersionCompareResponse.DiffLine> result = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < m && j < n) {
            if (oldLines.get(i).equals(newLines.get(j))) {
                result.add(new PolicyVersionCompareResponse.DiffLine("UNCHANGED", i + 1, j + 1, newLines.get(j)));
                i++;
                j++;
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                result.add(new PolicyVersionCompareResponse.DiffLine("REMOVED", i + 1, null, oldLines.get(i)));
                i++;
            } else {
                result.add(new PolicyVersionCompareResponse.DiffLine("ADDED", null, j + 1, newLines.get(j)));
                j++;
            }
        }
        while (i < m) {
            result.add(new PolicyVersionCompareResponse.DiffLine("REMOVED", i + 1, null, oldLines.get(i)));
            i++;
        }
        while (j < n) {
            result.add(new PolicyVersionCompareResponse.DiffLine("ADDED", null, j + 1, newLines.get(j)));
            j++;
        }
        return result;
    }

    private String loadInitialTermsMarkdown() {
        ClassPathResource resource = new ClassPathResource(INITIAL_TOS_RESOURCE);
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not load bundled Terms of Service resource: " + INITIAL_TOS_RESOURCE, ex);
        }
    }

    public static String sha256Hex(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private PolicyVersionResponse toResponse(PolicyVersion v) {
        return new PolicyVersionResponse(
                v.getId(),
                v.getPolicyType(),
                v.getAudience() != null ? v.getAudience() : PolicyAudience.ALL_USERS,
                v.getLanguage() != null ? v.getLanguage() : DEFAULT_LANGUAGE,
                v.getTitle(),
                v.getVersion(),
                v.getContentMarkdown(),
                v.getContentHash(),
                v.getStatus(),
                v.isRequiresReacceptance(),
                v.isMandatoryAcceptance(),
                v.getChangeSummary(),
                v.getPublishedAt(),
                v.getEffectiveAt(),
                v.getScheduledAt(),
                v.getArchivedAt(),
                v.getCreatedBy(),
                v.getUpdatedBy(),
                v.getPublishedBy(),
                v.getArchivedBy(),
                v.getScheduledBy(),
                v.getLockVersion(),
                v.getCreatedAt(),
                v.getUpdatedAt()
        );
    }

    private PolicyVersionSummaryResponse toSummary(PolicyVersion v) {
        return new PolicyVersionSummaryResponse(
                v.getId(),
                v.getPolicyType(),
                v.getAudience() != null ? v.getAudience() : PolicyAudience.ALL_USERS,
                v.getLanguage() != null ? v.getLanguage() : DEFAULT_LANGUAGE,
                v.getTitle(),
                v.getVersion(),
                v.getContentHash(),
                v.getStatus(),
                v.isRequiresReacceptance(),
                v.isMandatoryAcceptance(),
                v.getChangeSummary(),
                v.getPublishedAt(),
                v.getEffectiveAt(),
                v.getScheduledAt(),
                v.getArchivedAt(),
                v.getLockVersion(),
                v.getCreatedAt(),
                v.getUpdatedAt()
        );
    }
}
