package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.SystemWalletLalamoveSettleRequest;
import com.secondlife.secondlife.dto.response.SystemWalletBalanceDetails;
import com.secondlife.secondlife.dto.response.SystemWalletLalamoveSettlementResultResponse;
import com.secondlife.secondlife.dto.response.SystemWalletPendingLalamoveShipmentResponse;
import com.secondlife.secondlife.dto.response.SystemWalletResponse;
import com.secondlife.secondlife.dto.response.SystemWalletTransactionResponse;
import com.secondlife.secondlife.enums.SystemWalletFundCategory;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.SystemWalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/system-wallet")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') or (hasRole('STAFF') and (hasAuthority('STAFF_PAYOUT_REVIEW') or hasAuthority('STAFF_DISPUTE_REVIEW')))")
@Tag(name = "Admin - System Wallet", description = "Order escrow, collected shipping fees and earned commission in VND")
public class AdminSystemWalletController {
    private final SystemWalletService wallets;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping
    @Operation(summary = "Read product escrow, collected shipping, paid Hub fees and earned commission")
    public ApiResponse<SystemWalletResponse> get() { return ApiResponse.success(wallets.getWallet()); }

    @GetMapping("/balance-details")
    @Operation(summary = "Reconcile the current product escrow or shipping balance by order")
    public ApiResponse<SystemWalletBalanceDetails> balanceDetails(
            @RequestParam SystemWalletBalanceDetails.Fund fund, @ParameterObject Pageable pageable) {
        return ApiResponse.success(wallets.getBalanceDetails(fund, pageable));
    }

    @GetMapping("/transactions")
    @Operation(summary = "Read immutable order fund movements with optional filters")
    public ApiResponse<PageResponse<SystemWalletTransactionResponse>> transactions(
            @RequestParam(required = false) SystemWalletTransactionType type,
            @Parameter(description = "True selects nonzero shipping movements, false selects zero, omit for both")
            @RequestParam(required = false) Boolean hasShipping,
            @Parameter(description = "Order or inspection order UUID")
            @RequestParam(required = false) UUID orderId,
            @RequestParam(required = false) SystemWalletFundCategory fundCategory,
            @ParameterObject Pageable pageable) {
        return ApiResponse.success(PageResponse.from(wallets.getTransactions(type, hasShipping, orderId, fundCategory, pageable)));
    }

    @GetMapping("/lalamove-settlements/pending")
    @Operation(summary = "Danh sách vận đơn Lalamove đã hoàn tất chờ quyết toán trừ quỹ cước Ví hệ thống")
    public ApiResponse<PageResponse<SystemWalletPendingLalamoveShipmentResponse>> pendingLalamoveSettlements(
            @RequestParam(required = false) String leg,
            @RequestParam(required = false) String q,
            @ParameterObject Pageable pageable) {
        return ApiResponse.success(PageResponse.from(wallets.getPendingLalamoveSettlements(leg, q, pageable)));
    }

    @PostMapping("/lalamove-settlements")
    @PreAuthorize("hasRole('ADMIN') and (hasAuthority('ADMIN_COMMISSION_MANAGE') or hasAuthority('ADMIN_RBAC_MANAGE'))")
    @Operation(summary = "Admin xác nhận quyết toán cước Lalamove, trừ quỹ cước và ghi log bất biến vào Ví hệ thống")
    public ApiResponse<SystemWalletLalamoveSettlementResultResponse> settleLalamoveShipments(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody SystemWalletLalamoveSettleRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Quyết toán cước Lalamove vào Ví hệ thống thành công",
                wallets.settleLalamoveShipments(request, adminId));
    }
}
