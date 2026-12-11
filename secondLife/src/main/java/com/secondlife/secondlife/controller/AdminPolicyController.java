package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.CreatePolicyDraftRequest;
import com.secondlife.secondlife.dto.request.PolicyLifecycleActionRequest;
import com.secondlife.secondlife.dto.request.PublishPolicyVersionRequest;
import com.secondlife.secondlife.dto.request.SchedulePolicyVersionRequest;
import com.secondlife.secondlife.dto.request.UpdatePolicyDraftRequest;
import com.secondlife.secondlife.dto.response.PolicyConsentStatsResponse;
import com.secondlife.secondlife.dto.response.PolicyUserAcceptanceItemResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionAuditResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionCompareResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionSummaryResponse;
import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.PolicyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/policies")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMIN_CONFIG_MANAGE')")
@Tag(name = "Admin Policies", description = "System Admin Terms of Service & Policy management, versioning, scheduling, consent tracking and audit APIs")
public class AdminPolicyController {

    private final PolicyService policyService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/versions")
    @Operation(summary = "List and filter all policy versions across all statuses")
    public ResponseEntity<ApiResponse<PageResponse<PolicyVersionSummaryResponse>>> listVersions(
            @RequestParam(required = false) PolicyType type,
            @RequestParam(required = false) PolicyAudience audience,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) PolicyVersionStatus status,
            @RequestParam(required = false) String search,
            Pageable pageable
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Policy versions retrieved successfully",
                policyService.listAdminVersions(type, audience, language, status, search, pageable)
        ));
    }

    @GetMapping("/versions/compare")
    @Operation(summary = "Compare two policy versions line-by-line")
    public ResponseEntity<ApiResponse<PolicyVersionCompareResponse>> compareVersions(
            @RequestParam UUID fromVersionId,
            @RequestParam UUID toVersionId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Policy versions compared successfully",
                policyService.compareVersions(fromVersionId, toVersionId)
        ));
    }

    @GetMapping("/versions/{id}")
    @Operation(summary = "Get full details of any policy version (including drafts and scheduled)")
    public ResponseEntity<ApiResponse<PolicyVersionResponse>> getVersion(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Policy version retrieved successfully",
                policyService.getAdminVersion(id)
        ));
    }

    @PostMapping({"/versions/draft", "/versions/drafts"})
    @Operation(summary = "Create a new DRAFT policy version (optionally cloning from an existing version)")
    public ResponseEntity<ApiResponse<PolicyVersionResponse>> createDraft(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreatePolicyDraftRequest request
    ) {
        UUID adminId = currentUserProvider.resolveUserId(principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Policy draft created successfully",
                policyService.createDraft(adminId, request)
        ));
    }

    @PutMapping("/versions/{id}")
    @Operation(summary = "Update a DRAFT policy version with optional optimistic lock check")
    public ResponseEntity<ApiResponse<PolicyVersionResponse>> updateDraft(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdatePolicyDraftRequest request
    ) {
        UUID adminId = currentUserProvider.resolveUserId(principal);
        return ResponseEntity.ok(ApiResponse.success(
                "Policy draft updated successfully",
                policyService.updateDraft(adminId, id, request)
        ));
    }

    @DeleteMapping("/versions/{id}")
    @Operation(summary = "Delete a DRAFT policy version (published versions cannot be deleted)")
    public ResponseEntity<ApiResponse<Void>> deleteDraft(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID id
    ) {
        UUID adminId = currentUserProvider.resolveUserId(principal);
        policyService.deleteDraft(adminId, id);
        return ResponseEntity.ok(ApiResponse.success("Policy draft deleted successfully"));
    }

    @PostMapping("/versions/{id}/schedule")
    @Operation(summary = "Schedule a DRAFT policy version for automatic publication at a future effective timestamp")
    public ResponseEntity<ApiResponse<PolicyVersionResponse>> scheduleDraft(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody SchedulePolicyVersionRequest request
    ) {
        UUID adminId = currentUserProvider.resolveUserId(principal);
        return ResponseEntity.ok(ApiResponse.success(
                "Policy version scheduled successfully",
                policyService.scheduleDraft(adminId, id, request)
        ));
    }

    @PostMapping("/versions/{id}/cancel-schedule")
    @Operation(summary = "Cancel scheduled publication and return version to DRAFT")
    public ResponseEntity<ApiResponse<PolicyVersionResponse>> cancelSchedule(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID id,
            @RequestBody(required = false) PolicyLifecycleActionRequest request
    ) {
        UUID adminId = currentUserProvider.resolveUserId(principal);
        return ResponseEntity.ok(ApiResponse.success(
                "Scheduled publication cancelled successfully",
                policyService.cancelSchedule(adminId, id, request != null ? request.reason() : null)
        ));
    }

    @PostMapping("/versions/{id}/publish")
    @Operation(summary = "Publish a DRAFT or SCHEDULED policy version immediately and supersede the previous ACTIVE version")
    public ResponseEntity<ApiResponse<PolicyVersionResponse>> publishVersion(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID id,
            @RequestBody(required = false) PolicyLifecycleActionRequest request
    ) {
        UUID adminId = currentUserProvider.resolveUserId(principal);
        return ResponseEntity.ok(ApiResponse.success(
                "Policy version published successfully",
                policyService.publishVersion(adminId, id, request)
        ));
    }

    @PostMapping("/versions/{id}/archive")
    @Operation(summary = "Archive an ACTIVE or SCHEDULED policy version")
    public ResponseEntity<ApiResponse<PolicyVersionResponse>> archiveVersion(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID id,
            @RequestBody(required = false) PolicyLifecycleActionRequest request
    ) {
        UUID adminId = currentUserProvider.resolveUserId(principal);
        return ResponseEntity.ok(ApiResponse.success(
                "Policy version archived successfully",
                policyService.archiveVersion(adminId, id, request != null ? request.reason() : null)
        ));
    }

    @PostMapping("/versions")
    @Operation(summary = "Publish a new immutable policy version directly and supersede the previous active version")
    public ResponseEntity<ApiResponse<PolicyVersionResponse>> publishNewVersion(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody PublishPolicyVersionRequest request
    ) {
        UUID adminId = currentUserProvider.resolveUserId(principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Policy version published successfully",
                policyService.publishNewVersion(adminId, request)
        ));
    }

    @GetMapping({"/versions/{id}/consent-stats", "/versions/{id}/stats"})
    @Operation(summary = "Get aggregated user consent statistics for a policy version")
    public ResponseEntity<ApiResponse<PolicyConsentStatsResponse>> getConsentStats(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Policy consent statistics retrieved successfully",
                policyService.getConsentStats(id)
        ));
    }

    @GetMapping("/versions/{id}/acceptances")
    @Operation(summary = "List user acceptance statuses for a policy version (privacy-safe admin view)")
    public ResponseEntity<ApiResponse<PageResponse<PolicyUserAcceptanceItemResponse>>> getUserAcceptances(
            @PathVariable UUID id,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String search,
            Pageable pageable
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Policy user acceptances retrieved successfully",
                policyService.getUserAcceptances(id, status, role, search, pageable)
        ));
    }

    @GetMapping("/versions/{id}/audits")
    @Operation(summary = "List immutable audit logs for a specific policy version")
    public ResponseEntity<ApiResponse<PageResponse<PolicyVersionAuditResponse>>> listVersionAudits(
            @PathVariable UUID id,
            Pageable pageable
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Policy version audit logs retrieved successfully",
                policyService.listAudits(id, pageable)
        ));
    }

    @GetMapping("/audits")
    @Operation(summary = "List immutable policy version audit logs")
    public ResponseEntity<ApiResponse<PageResponse<PolicyVersionAuditResponse>>> listAudits(
            @RequestParam(required = false) UUID versionId,
            Pageable pageable
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Policy audit logs retrieved successfully",
                policyService.listAudits(versionId, pageable)
        ));
    }
}
