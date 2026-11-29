package com.secondlife.secondlife.service;

import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.AcceptPolicyRequest;
import com.secondlife.secondlife.dto.request.CreatePolicyDraftRequest;
import com.secondlife.secondlife.dto.request.PolicyLifecycleActionRequest;
import com.secondlife.secondlife.dto.request.SchedulePolicyVersionRequest;
import com.secondlife.secondlife.dto.request.UpdatePolicyDraftRequest;
import com.secondlife.secondlife.dto.response.PolicyConsentStatsResponse;
import com.secondlife.secondlife.dto.response.PolicyUserAcceptanceItemResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionCompareResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionResponse;
import com.secondlife.secondlife.entity.PolicyVersion;
import com.secondlife.secondlife.entity.PolicyVersionAudit;
import com.secondlife.secondlife.entity.Role;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.entity.UserPolicyAcceptance;
import com.secondlife.secondlife.entity.UserProfile;
import com.secondlife.secondlife.enums.AccountStatus;
import com.secondlife.secondlife.enums.PolicyAcceptanceContext;
import com.secondlife.secondlife.enums.PolicyAcceptanceSource;
import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyAuditAction;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.ForbiddenException;
import com.secondlife.secondlife.exception.InvalidRequestFieldException;
import com.secondlife.secondlife.repository.PolicyVersionAuditRepository;
import com.secondlife.secondlife.repository.PolicyVersionRepository;
import com.secondlife.secondlife.repository.UserPolicyAcceptanceEventRepository;
import com.secondlife.secondlife.repository.UserPolicyAcceptanceRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.scheduler.PolicyActivationScheduler;
import com.secondlife.secondlife.service.impl.PolicyServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminPolicyLifecycleTest {

    @Mock private PolicyVersionRepository policyVersionRepository;
    @Mock private UserPolicyAcceptanceRepository acceptanceRepository;
    @Mock private UserPolicyAcceptanceEventRepository eventRepository;
    @Mock private UserRepository userRepository;
    @Mock private PolicyVersionAuditRepository auditRepository;

    @InjectMocks
    private PolicyServiceImpl policyService;

    private UUID adminId;

    @BeforeEach
    void setUp() {
        adminId = UUID.randomUUID();
    }

    @Test
    void createDraft_AndCloneFromVersion_ShouldComputeHashSuggestVersionAndRecordAudit() {
        PolicyVersion source = policy(PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", "1.0.0", PolicyVersionStatus.ACTIVE);
        source.setContentMarkdown("# Original Terms\nLine 2");

        when(policyVersionRepository.findById(source.getId())).thenReturn(Optional.of(source));
        when(policyVersionRepository.findByPolicyTypeAndAudienceAndLanguageOrderByCreatedAtDesc(
                PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi"))
                .thenReturn(List.of(source));
        when(policyVersionRepository.existsByPolicyTypeAndAudienceAndLanguageAndVersion(
                PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", "1.1.0"))
                .thenReturn(false);
        when(policyVersionRepository.save(any(PolicyVersion.class))).thenAnswer(inv -> inv.getArgument(0));

        PolicyVersionResponse cloned = policyService.createDraft(adminId, new CreatePolicyDraftRequest(
                null, null, null, null, null, null, null, null, null, "Bản cập nhật Q4", source.getId()
        ));

        assertEquals(PolicyVersionStatus.DRAFT, cloned.status());
        assertEquals("1.1.0", cloned.version());
        assertEquals(PolicyServiceImpl.sha256Hex("# Original Terms\nLine 2"), cloned.contentHash());
        assertEquals(adminId, cloned.createdBy());

        ArgumentCaptor<PolicyVersionAudit> auditCaptor = ArgumentCaptor.forClass(PolicyVersionAudit.class);
        verify(auditRepository).save(auditCaptor.capture());
        assertEquals(PolicyAuditAction.CLONE_FROM_VERSION, auditCaptor.getValue().getAction());
        assertEquals(adminId, auditCaptor.getValue().getActorId());
    }

    @Test
    void createDraft_ShouldRejectXssPayloadsAndContradictoryFlags() {
        for (String payload : List.of(
                "# Terms\n<script>alert(1)</script>",
                "[click](javascript:alert(1))",
                "<img src=x onerror=alert(1)>",
                "<div onclick=\"evil()\">hi</div>"
        )) {
            InvalidRequestFieldException ex = assertThrows(
                    InvalidRequestFieldException.class,
                    () -> policyService.createDraft(adminId, new CreatePolicyDraftRequest(
                            PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi",
                            "Seller Terms", "1.0.0", payload, null, true, true, null, null
                    ))
            );
            assertEquals("contentMarkdown", ex.getField());
        }

        InvalidRequestFieldException flagEx = assertThrows(
                InvalidRequestFieldException.class,
                () -> policyService.createDraft(adminId, new CreatePolicyDraftRequest(
                        PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi",
                        "Seller Terms", "1.0.0", "# Clean markdown", null, true, false, null, null
                ))
        );
        assertEquals("requiresReacceptance", flagEx.getField());
    }

    @Test
    void updateDraft_ShouldSupportOptimisticLockingAndBlockNonDrafts() {
        PolicyVersion draft = policy(PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi", "1.0.0", PolicyVersionStatus.DRAFT);
        draft.setLockVersion(2L);
        when(policyVersionRepository.findById(draft.getId())).thenReturn(Optional.of(draft));

        // Optimistic lock mismatch -> 409
        assertThrows(ConflictException.class, () -> policyService.updateDraft(adminId, draft.getId(),
                new UpdatePolicyDraftRequest("New Title", null, null, null, "# Updated", null, null, null, null, 1L)));

        when(policyVersionRepository.existsByPolicyTypeAndAudienceAndLanguageAndVersionAndIdNot(
                PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi", "1.0.1", draft.getId())).thenReturn(false);
        when(policyVersionRepository.save(any(PolicyVersion.class))).thenAnswer(inv -> inv.getArgument(0));

        PolicyVersionResponse updated = policyService.updateDraft(adminId, draft.getId(),
                new UpdatePolicyDraftRequest("Updated Title", "1.0.1", null, null, "# Updated Content", null, null, null, "Fixes", 2L));

        assertEquals("Updated Title", updated.title());
        assertEquals("1.0.1", updated.version());
        assertEquals(PolicyServiceImpl.sha256Hex("# Updated Content"), updated.contentHash());
        verify(auditRepository).save(argThat(a -> a.getAction() == PolicyAuditAction.UPDATE_DRAFT));

        // Active / Superseded / Archived cannot be edited or deleted
        for (PolicyVersionStatus immutableStatus : List.of(
                PolicyVersionStatus.ACTIVE, PolicyVersionStatus.SUPERSEDED, PolicyVersionStatus.ARCHIVED)) {
            PolicyVersion locked = policy(PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", "1.0.0", immutableStatus);
            when(policyVersionRepository.findById(locked.getId())).thenReturn(Optional.of(locked));
            assertThrows(ConflictException.class, () -> policyService.updateDraft(adminId, locked.getId(),
                    new UpdatePolicyDraftRequest("Hack", null, null, null, "# Hack", null, null, null, null, null)));
            assertThrows(ConflictException.class, () -> policyService.deleteDraft(adminId, locked.getId()));
        }
    }

    @Test
    void deleteDraft_ShouldAuditBeforeDeleting() {
        PolicyVersion draft = policy(PolicyType.BUYER_TERMS, PolicyAudience.BUYER, "vi", "1.0.0", PolicyVersionStatus.DRAFT);
        when(policyVersionRepository.findById(draft.getId())).thenReturn(Optional.of(draft));

        policyService.deleteDraft(adminId, draft.getId());

        verify(auditRepository).save(argThat(a -> a.getAction() == PolicyAuditAction.DELETE_DRAFT
                && a.getPolicyVersionId().equals(draft.getId())));
        verify(policyVersionRepository).delete(draft);
    }

    @Test
    void scheduleCancelAndAutoActivateViaScheduler_ShouldEnforceFutureTimeAndSupersedePreviousActive() {
        PolicyVersion draft = policy(PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi", "2.0.0", PolicyVersionStatus.DRAFT);
        when(policyVersionRepository.findById(draft.getId())).thenReturn(Optional.of(draft));
        when(policyVersionRepository.save(any(PolicyVersion.class))).thenAnswer(inv -> inv.getArgument(0));

        // Reject past effectiveAt
        InvalidRequestFieldException pastEx = assertThrows(
                InvalidRequestFieldException.class,
                () -> policyService.scheduleDraft(adminId, draft.getId(),
                        new SchedulePolicyVersionRequest(Instant.now().minusSeconds(60), "Past"))
        );
        assertEquals("effectiveAt", pastEx.getField());

        // Schedule future
        Instant futureAt = Instant.now().plusSeconds(3600);
        PolicyVersionResponse scheduled = policyService.scheduleDraft(adminId, draft.getId(),
                new SchedulePolicyVersionRequest(futureAt, "Scheduled launch"));
        assertEquals(PolicyVersionStatus.SCHEDULED, scheduled.status());
        assertEquals(futureAt, scheduled.effectiveAt());
        assertEquals(adminId, scheduled.scheduledBy());

        // Cancel schedule -> back to DRAFT
        PolicyVersionResponse cancelled = policyService.cancelSchedule(adminId, draft.getId(), "Postponed");
        assertEquals(PolicyVersionStatus.DRAFT, cancelled.status());
        assertNull(cancelled.scheduledBy());

        // Re-schedule and auto-activate via scheduler
        policyService.scheduleDraft(adminId, draft.getId(),
                new SchedulePolicyVersionRequest(Instant.now().plusSeconds(120), "Re-scheduled"));
        PolicyVersion currentActive = policy(PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi", "1.0.0", PolicyVersionStatus.ACTIVE);

        when(policyVersionRepository.findDueScheduledVersionsForUpdate(any(Instant.class)))
                .thenReturn(List.of(draft));
        when(policyVersionRepository.findByPolicyTypeAndAudienceAndLanguageAndStatus(
                PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi", PolicyVersionStatus.ACTIVE))
                .thenReturn(Optional.of(currentActive));

        PolicyActivationScheduler scheduler = new PolicyActivationScheduler(policyService);
        scheduler.activateScheduledPolicies();

        assertEquals(PolicyVersionStatus.SUPERSEDED, currentActive.getStatus());
        assertEquals(PolicyVersionStatus.ACTIVE, draft.getStatus());
        assertNotNull(draft.getPublishedAt());
        verify(auditRepository).save(argThat(a -> a.getAction() == PolicyAuditAction.AUTO_PUBLISH));
        verify(auditRepository).save(argThat(a -> a.getAction() == PolicyAuditAction.SUPERSEDE));
    }

    @Test
    void publishAndArchive_ShouldGuardSoleActiveGeneralTos() {
        PolicyVersion activeGeneralTos = policy(PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", "1.0.0", PolicyVersionStatus.ACTIVE);
        when(policyVersionRepository.findById(activeGeneralTos.getId())).thenReturn(Optional.of(activeGeneralTos));

        // Cannot archive sole active TERMS_OF_SERVICE (ALL_USERS, vi)
        assertThrows(ConflictException.class,
                () -> policyService.archiveVersion(adminId, activeGeneralTos.getId(), "Try remove"));

        // Can archive SELLER_TERMS active version
        PolicyVersion activeSeller = policy(PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi", "1.0.0", PolicyVersionStatus.ACTIVE);
        when(policyVersionRepository.findById(activeSeller.getId())).thenReturn(Optional.of(activeSeller));
        when(policyVersionRepository.save(any(PolicyVersion.class))).thenAnswer(inv -> inv.getArgument(0));

        PolicyVersionResponse archived = policyService.archiveVersion(adminId, activeSeller.getId(), "Deprecated");
        assertEquals(PolicyVersionStatus.ARCHIVED, archived.status());
        assertEquals(adminId, archived.archivedBy());
        assertNotNull(archived.archivedAt());

        // Publish draft supersedes activeGeneralTos
        PolicyVersion draftTosV2 = policy(PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", "2.0.0", PolicyVersionStatus.DRAFT);
        when(policyVersionRepository.findById(draftTosV2.getId())).thenReturn(Optional.of(draftTosV2));
        when(policyVersionRepository.findByPolicyTypeAndAudienceAndLanguageAndStatus(
                PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", PolicyVersionStatus.ACTIVE))
                .thenReturn(Optional.of(activeGeneralTos));

        PolicyVersionResponse published = policyService.publishVersion(
                adminId, draftTosV2.getId(), new PolicyLifecycleActionRequest(null, "Go live"));
        assertEquals(PolicyVersionStatus.ACTIVE, published.status());
        assertEquals(PolicyVersionStatus.SUPERSEDED, activeGeneralTos.getStatus());
    }

    @Test
    void compareVersions_ShouldProduceAccurateLineDiff() {
        PolicyVersion v1 = policy(PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", "1.0.0", PolicyVersionStatus.SUPERSEDED);
        v1.setContentMarkdown("Line 1\nOld Line 2\nLine 3");
        PolicyVersion v2 = policy(PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", "2.0.0", PolicyVersionStatus.ACTIVE);
        v2.setContentMarkdown("Line 1\nNew Line 2\nLine 3\nLine 4");

        when(policyVersionRepository.findById(v1.getId())).thenReturn(Optional.of(v1));
        when(policyVersionRepository.findById(v2.getId())).thenReturn(Optional.of(v2));

        PolicyVersionCompareResponse diff = policyService.compareVersions(v1.getId(), v2.getId());

        assertEquals(2, diff.unchangedLines());
        assertEquals(1, diff.removedLines());
        assertEquals(2, diff.addedLines());
        assertTrue(diff.diffLines().stream().anyMatch(d -> d.type().equals("REMOVED") && d.content().equals("Old Line 2")));
        assertTrue(diff.diffLines().stream().anyMatch(d -> d.type().equals("ADDED") && d.content().equals("Line 4")));
    }

    @Test
    void consentStatsAndUserAcceptances_ShouldCountMultiRoleUsersOnceAndProtectPii() throws Exception {
        PolicyVersion v1 = policy(PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", "1.0.0", PolicyVersionStatus.SUPERSEDED);
        PolicyVersion v2 = policy(PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi", "2.0.0", PolicyVersionStatus.ACTIVE);
        v2.setRequiresReacceptance(true);

        User buyerSeller = userWithRoles("Alice Multi", "alice@secret.vn", "BUYER", "SELLER");
        User buyerReaccept = userWithRoles("Bob Legacy", "bob@secret.vn", "BUYER");
        User inspectorPending = userWithRoles("Charlie Inspector", "charlie@secret.vn", "INSPECTOR");

        UserPolicyAcceptance accV2 = new UserPolicyAcceptance();
        accV2.setUser(buyerSeller);
        accV2.setPolicyVersion(v2);
        accV2.setFirstAcceptedAt(Instant.now());
        accV2.setLastConfirmedAt(Instant.now());
        accV2.setSource(PolicyAcceptanceSource.WEB);
        accV2.setContext(PolicyAcceptanceContext.POLICY_UPDATE);

        UserPolicyAcceptance accV1 = new UserPolicyAcceptance();
        accV1.setUser(buyerReaccept);
        accV1.setPolicyVersion(v1);
        accV1.setFirstAcceptedAt(Instant.now().minusSeconds(500));
        accV1.setLastConfirmedAt(Instant.now().minusSeconds(500));
        accV1.setSource(PolicyAcceptanceSource.MOBILE_BUYER);
        accV1.setContext(PolicyAcceptanceContext.REGISTER);

        when(policyVersionRepository.findById(v2.getId())).thenReturn(Optional.of(v2));
        when(userRepository.findActiveUsersByRoleCodes(PolicyAudience.ALL_USERS.targetRoleCodes()))
                .thenReturn(List.of(buyerSeller, buyerReaccept, inspectorPending));
        when(acceptanceRepository.findHistoryByUserIdsAndScope(
                List.of(buyerSeller.getId(), buyerReaccept.getId(), inspectorPending.getId()),
                PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi"))
                .thenReturn(List.of(accV2, accV1));

        PolicyConsentStatsResponse stats = policyService.getConsentStats(v2.getId());
        assertEquals(3L, stats.eligibleUserCount());
        assertEquals(1L, stats.acceptedCount());
        assertEquals(2L, stats.pendingCount());
        assertEquals(1L, stats.reacceptanceNeededCount());
        assertEquals(33.33, stats.completionPercentage());
        assertEquals(1L, stats.acceptedBySource().get("WEB"));

        PageResponse<PolicyUserAcceptanceItemResponse> reacceptPage = policyService.getUserAcceptances(
                v2.getId(), "REACCEPTANCE_REQUIRED", "BUYER", "Bob", PageRequest.of(0, 10));
        assertEquals(1, reacceptPage.items().size());
        PolicyUserAcceptanceItemResponse item = reacceptPage.items().get(0);
        assertEquals("Bob Legacy", item.displayName());
        assertEquals("1.0.0", item.lastAcceptedVersion());
        assertEquals("REACCEPTANCE_REQUIRED", item.acceptanceStatus());
        assertFalse(item.displayName().contains("@"));
    }

    @Test
    void acceptCurrentPolicy_ShouldEnforceAudienceIsolationBetweenRoles() throws Exception {
        PolicyVersion inspectorPolicy = policy(PolicyType.INSPECTOR_TERMS, PolicyAudience.INSPECTOR, "vi", "1.0.0", PolicyVersionStatus.ACTIVE);
        User inspectionCenterUser = userWithRoles("Center A", "center@secondlife.vn", "INSPECTION_CENTER");

        when(policyVersionRepository.findById(inspectorPolicy.getId())).thenReturn(Optional.of(inspectorPolicy));
        when(userRepository.findByIdWithAuthorities(inspectionCenterUser.getId())).thenReturn(Optional.of(inspectionCenterUser));

        assertThrows(ForbiddenException.class, () -> policyService.acceptCurrentPolicy(
                inspectionCenterUser.getId(),
                new AcceptPolicyRequest(inspectorPolicy.getId(), true, "WEB", "POLICY_UPDATE")
        ));
    }

    private static PolicyVersion policy(PolicyType type, PolicyAudience audience, String language, String ver, PolicyVersionStatus status) {
        PolicyVersion p = new PolicyVersion();
        p.setId(UUID.randomUUID());
        p.setPolicyType(type);
        p.setAudience(audience);
        p.setLanguage(language);
        p.setTitle(type.name() + " " + ver);
        p.setVersion(ver);
        p.setContentMarkdown("# " + type.name() + " " + ver);
        p.setContentHash(PolicyServiceImpl.sha256Hex(p.getContentMarkdown()));
        p.setStatus(status);
        p.setMandatoryAcceptance(true);
        p.setRequiresReacceptance(true);
        p.setLockVersion(0L);
        return p;
    }

    private static User userWithRoles(String fullName, String email, String... roleCodes) throws Exception {
        User u = new User(email, "hash", AccountStatus.ACTIVE);
        Field idField = User.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(u, UUID.randomUUID());
        u.setProfile(new UserProfile(u, fullName, null, null));
        for (String code : roleCodes) {
            u.addRole(new Role(code, code, code));
        }
        return u;
    }
}
