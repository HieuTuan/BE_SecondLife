package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.ClearBuyerCooldownRequest;
import com.secondlife.secondlife.dto.request.UpdateBuyerAntiSpamPolicyRequest;
import com.secondlife.secondlife.dto.response.AdminBuyerTrustSummaryResponse;
import com.secondlife.secondlife.dto.response.BuyerAbuseEventResponse;
import com.secondlife.secondlife.dto.response.BuyerAntiSpamPolicyResponse;
import com.secondlife.secondlife.enums.BuyerRiskLevel;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.service.BuyerAntiSpamPolicyService;
import com.secondlife.secondlife.service.BuyerTrustService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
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
@RequestMapping("/api/v1/admin/anti-spam")
@RequiredArgsConstructor
@Tag(name = "Admin - Buyer Anti-Spam & Trust", description = "Configure anti-spam thresholds and monitor buyer trust/cooldowns")
public class AdminBuyerAntiSpamController {

    private final BuyerAntiSpamPolicyService policyService;
    private final BuyerTrustService buyerTrustService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/policy")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Get active buyer anti-spam policy thresholds")
    public ResponseEntity<ApiResponse<BuyerAntiSpamPolicyResponse>> getPolicy() {
        return ResponseEntity.ok(ApiResponse.success("Lấy cấu hình chống spam thành công", policyService.getPolicyResponse()));
    }

    @PutMapping("/policy")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Update buyer anti-spam policy thresholds")
    public ResponseEntity<ApiResponse<BuyerAntiSpamPolicyResponse>> updatePolicy(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody UpdateBuyerAntiSpamPolicyRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Cập nhật cấu hình chống spam thành công",
                policyService.updatePolicy(adminId, request)));
    }

    @GetMapping("/buyer-trust")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF') and hasAnyAuthority('USER_READ_ANY', 'STAFF_FRAUD_REVIEW')")
    @Operation(summary = "List buyer trust profiles with filters and DB pagination")
    public ResponseEntity<ApiResponse<PageResponse<AdminBuyerTrustSummaryResponse>>> listBuyerTrust(
            @RequestParam(required = false) BuyerRiskLevel riskLevel,
            @RequestParam(defaultValue = "false") boolean flaggedOnly,
            @RequestParam(defaultValue = "false") boolean cooldownOnly,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy danh sách uy tín người mua thành công",
                PageResponse.from(buyerTrustService.searchBuyerTrustProfiles(riskLevel, flaggedOnly, cooldownOnly, q, pageable))));
    }

    @GetMapping("/buyer-trust/{userId}/events")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF') and hasAnyAuthority('USER_READ_ANY', 'STAFF_FRAUD_REVIEW')")
    @Operation(summary = "Get abuse/trust event history for a buyer")
    public ResponseEntity<ApiResponse<PageResponse<BuyerAbuseEventResponse>>> getBuyerEvents(
            @PathVariable UUID userId,
            @PageableDefault(size = 15) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy lịch sử vi phạm thành công",
                PageResponse.from(buyerTrustService.getBuyerAbuseEvents(userId, pageable))));
    }

    @PostMapping("/buyer-trust/{userId}/clear-cooldown")
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('USER_STATUS_UPDATE', 'ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Clear buyer cooldown and reset fraud flag with audit reason")
    public ResponseEntity<ApiResponse<AdminBuyerTrustSummaryResponse>> clearCooldown(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID userId,
            @Valid @RequestBody ClearBuyerCooldownRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Đã gỡ hạn chế tạm thời cho người mua",
                buyerTrustService.clearCooldown(adminId, userId, request.reason())));
    }
}
