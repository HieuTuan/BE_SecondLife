package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.CreateInspectionCenterRequest;
import com.secondlife.secondlife.dto.request.SellerVerificationReviewRequest;
import com.secondlife.secondlife.dto.response.AdminSellerVerificationDetailResponse;
import com.secondlife.secondlife.dto.response.SellerVerificationResponse;
import com.secondlife.secondlife.dto.response.UserSummaryResponse;
import com.secondlife.secondlife.enums.EkycStatus;
import com.secondlife.secondlife.enums.ReasonCode;
import com.secondlife.secondlife.enums.RiskStatus;
import com.secondlife.secondlife.enums.SellerVerificationStatus;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.SellerVerificationService;
import com.secondlife.secondlife.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@Tag(name = "Admin - Seller Verifications", description = "Admin seller verification review and Inspection Center provisioning APIs")
public class AdminSellerVerificationController {

    private final SellerVerificationService sellerVerificationService;
    private final UserService userService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/seller-verifications")
    @Operation(summary = "Get seller verifications with filters (status, ekycStatus, riskStatus, reasonCode) and pagination")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('SELLER_VERIFICATION_READ_ANY')")
    public ResponseEntity<ApiResponse<PageResponse<SellerVerificationResponse>>> getSellerVerifications(
            @RequestParam(required = false) SellerVerificationStatus status,
            @RequestParam(required = false) EkycStatus ekycStatus,
            @RequestParam(required = false) RiskStatus riskStatus,
            @RequestParam(required = false) ReasonCode reasonCode,
            @ParameterObject @SortDefault(sort = "submittedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PageResponse<SellerVerificationResponse> response = sellerVerificationService.getAdminVerifications(
                status, ekycStatus, riskStatus, reasonCode, pageable
        );
        return ResponseEntity.ok(ApiResponse.success("Get seller verifications successfully", response));
    }

    @GetMapping("/seller-verifications/{id}")
    @Operation(summary = "Get detailed seller verification by ID including eKYC metrics and event history")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('SELLER_VERIFICATION_READ_ANY')")
    public ResponseEntity<ApiResponse<AdminSellerVerificationDetailResponse>> getSellerVerificationById(
            @PathVariable UUID id
    ) {
        AdminSellerVerificationDetailResponse response = sellerVerificationService.getAdminVerificationById(id);
        return ResponseEntity.ok(ApiResponse.success("Get seller verification details successfully", response));
    }

    @PostMapping("/seller-verifications/{id}/approve")
    @Operation(summary = "Approve seller verification in NEEDS_REVIEW status and assign SELLER role")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('SELLER_VERIFICATION_REVIEW')")
    public ResponseEntity<ApiResponse<SellerVerificationResponse>> approveSellerVerification(
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @PathVariable UUID id
    ) {
        UUID adminId = currentUserProvider.resolveUserId(currentAdmin);
        SellerVerificationResponse response = sellerVerificationService.approveVerification(adminId, id);
        return ResponseEntity.ok(ApiResponse.success("Seller verification approved and SELLER role assigned successfully", response));
    }

    @PostMapping("/seller-verifications/{id}/reject")
    @Operation(summary = "Reject seller verification in NEEDS_REVIEW status with structured rejection reason")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('SELLER_VERIFICATION_REVIEW')")
    public ResponseEntity<ApiResponse<SellerVerificationResponse>> rejectSellerVerification(
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @PathVariable UUID id,
            @Valid @RequestBody SellerVerificationReviewRequest request
    ) {
        UUID adminId = currentUserProvider.resolveUserId(currentAdmin);
        SellerVerificationResponse response = sellerVerificationService.rejectVerification(adminId, id, request);
        return ResponseEntity.ok(ApiResponse.success("Seller verification rejected", response));
    }

    @PostMapping("/seller-verifications/{id}/request-resubmit")
    @Operation(summary = "Request seller to resubmit documents with reason")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('SELLER_VERIFICATION_REVIEW')")
    public ResponseEntity<ApiResponse<SellerVerificationResponse>> requestResubmitSellerVerification(
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @PathVariable UUID id,
            @Valid @RequestBody SellerVerificationReviewRequest request
    ) {
        UUID adminId = currentUserProvider.resolveUserId(currentAdmin);
        SellerVerificationResponse response = sellerVerificationService.requestResubmitVerification(adminId, id, request);
        return ResponseEntity.ok(ApiResponse.success("Seller verification requested to resubmit", response));
    }

    @PostMapping("/seller-verifications/{id}/retry-ekyc")
    @Operation(summary = "Retry eKYC for a pending verification after a provider error")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('SELLER_VERIFICATION_REVIEW')")
    public ResponseEntity<ApiResponse<SellerVerificationResponse>> retrySellerVerification(
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @PathVariable UUID id
    ) {
        UUID adminId = currentUserProvider.resolveUserId(currentAdmin);
        SellerVerificationResponse response = sellerVerificationService.retryPendingVerification(adminId, id);
        return ResponseEntity.ok(ApiResponse.success("Seller verification eKYC retried", response));
    }

    @PostMapping("/inspection-center-accounts")
    @Operation(summary = "Create Inspection Center partner account")
    @PreAuthorize("hasAuthority('INSPECTION_CENTER_ACCOUNT_MANAGE')")
    public ResponseEntity<ApiResponse<UserSummaryResponse>> createInspectionCenterAccount(
            @Valid @RequestBody CreateInspectionCenterRequest request
    ) {
        UserSummaryResponse response = userService.createInspectionCenterAccount(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Inspection Center account provisioned successfully", response));
    }
}
