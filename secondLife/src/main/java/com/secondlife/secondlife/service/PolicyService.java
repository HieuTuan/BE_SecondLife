package com.secondlife.secondlife.service;

import com.secondlife.secondlife.common.PageResponse;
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
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.PolicyAcceptanceContext;
import com.secondlife.secondlife.enums.PolicyAcceptanceSource;
import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface PolicyService {

    PolicyVersionResponse getCurrentPolicy(PolicyType type);

    PolicyVersionResponse getCurrentPolicy(PolicyType type, PolicyAudience audience, String language);

    PolicyVersionResponse getPublishedPolicyVersion(UUID versionId);

    List<PolicyVersionSummaryResponse> listPublishedVersions(PolicyType type);

    List<PolicyVersionSummaryResponse> listPublishedVersions(PolicyType type, PolicyAudience audience, String language);

    PolicyVersion validateExplicitAcceptance(Boolean acceptTerms, UUID policyVersionId, PolicyType type);

    void recordAcceptance(User user, PolicyVersion version, PolicyAcceptanceSource source, PolicyAcceptanceContext context);

    void recordAcceptance(User user, PolicyVersion version, PolicyAcceptanceSource source, PolicyAcceptanceContext context, String locale);

    PolicyAcceptanceStatusResponse getAcceptanceStatus(UUID userId, PolicyType type);

    PolicyAcceptanceStatusResponse getAcceptanceStatus(UUID userId, PolicyType type, PolicyAudience audience, String language);

    List<PolicyVersionResponse> getApplicableActivePolicies(UUID userId);

    PendingPoliciesResponse getPendingPolicies(UUID userId);

    List<PolicyAcceptanceStatusResponse> getPendingMandatoryPoliciesFast(UUID userId, Set<String> roleCodes);

    PolicyAcceptanceStatusResponse acceptCurrentPolicy(UUID userId, AcceptPolicyRequest request);

    PolicyVersionResponse publishNewVersion(PublishPolicyVersionRequest request);

    PolicyVersionResponse publishNewVersion(UUID adminId, PublishPolicyVersionRequest request);

    PageResponse<PolicyVersionSummaryResponse> listAdminVersions(
            PolicyType type,
            PolicyAudience audience,
            String language,
            PolicyVersionStatus status,
            String search,
            Pageable pageable
    );

    PolicyVersionResponse getAdminVersion(UUID id);

    PolicyVersionResponse createDraft(UUID adminId, CreatePolicyDraftRequest request);

    PolicyVersionResponse updateDraft(UUID adminId, UUID id, UpdatePolicyDraftRequest request);

    void deleteDraft(UUID adminId, UUID id);

    PolicyVersionResponse scheduleDraft(UUID adminId, UUID id, SchedulePolicyVersionRequest request);

    PolicyVersionResponse cancelSchedule(UUID adminId, UUID id, String reason);

    PolicyVersionResponse publishVersion(UUID adminId, UUID id, PolicyLifecycleActionRequest request);

    PolicyVersionResponse archiveVersion(UUID adminId, UUID id, String reason);

    int activateDueScheduledVersions();

    PolicyVersionCompareResponse compareVersions(UUID fromVersionId, UUID toVersionId);

    PolicyConsentStatsResponse getConsentStats(UUID versionId);

    PageResponse<PolicyUserAcceptanceItemResponse> getUserAcceptances(
            UUID versionId,
            String statusFilter,
            String roleFilter,
            String search,
            Pageable pageable
    );

    PageResponse<PolicyVersionAuditResponse> listAudits(UUID versionId, Pageable pageable);

    void ensureInitialTermsSeeded();
}
