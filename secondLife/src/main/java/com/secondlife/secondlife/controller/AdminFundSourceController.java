package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.FundReconciliationUpdateRequest;
import com.secondlife.secondlife.dto.request.FundSourceAssignAccountRequest;
import com.secondlife.secondlife.dto.request.FundSourceStatusUpdateRequest;
import com.secondlife.secondlife.dto.request.PlatformFundSourceAccountRequest;
import com.secondlife.secondlife.dto.response.FundFlowSummaryResponse;
import com.secondlife.secondlife.dto.response.FundSourceTransactionResponse;
import com.secondlife.secondlife.dto.response.PlatformFundSourceAccountAuditResponse;
import com.secondlife.secondlife.dto.response.PlatformFundSourceAccountResponse;
import com.secondlife.secondlife.dto.response.TransactionFlowTraceResponse;
import com.secondlife.secondlife.enums.FundFlowDirection;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.FundSourceTransactionType;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.FundSourceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') and (hasAuthority('ADMIN_COMMISSION_MANAGE') or hasAuthority('ADMIN_RBAC_MANAGE'))")
@Tag(name = "Admin - Fund Sources & Reconciliation", description = "Quản lý tài khoản nguồn tiền, lịch sử dòng tiền và đối soát thủ công")
public class AdminFundSourceController {

    private final FundSourceService fundSourceService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/fund-sources")
    @Operation(summary = "Danh sách tài khoản nguồn tiền SecondLife kèm thống kê dòng tiền đã ghi nhận")
    public ApiResponse<List<PlatformFundSourceAccountResponse>> getAllFundSources() {
        return ApiResponse.success(fundSourceService.getAllFundSourceAccounts());
    }

    @GetMapping("/fund-sources/{id}")
    @Operation(summary = "Chi tiết tài khoản nguồn tiền (hiển thị đủ số tài khoản cho Admin chỉnh sửa)")
    public ApiResponse<PlatformFundSourceAccountResponse> getFundSource(@PathVariable UUID id) {
        return ApiResponse.success(fundSourceService.getFundSourceAccount(id));
    }

    @PostMapping("/fund-sources")
    @Operation(summary = "Tạo tài khoản nguồn tiền mới")
    public ApiResponse<PlatformFundSourceAccountResponse> createFundSource(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody PlatformFundSourceAccountRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Tạo tài khoản nguồn tiền thành công",
                fundSourceService.createFundSourceAccount(request, adminId));
    }

    @PutMapping("/fund-sources/{id}")
    @Operation(summary = "Cập nhật thông tin tài khoản nguồn tiền")
    public ApiResponse<PlatformFundSourceAccountResponse> updateFundSource(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID id,
            @Valid @RequestBody PlatformFundSourceAccountRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Cập nhật tài khoản nguồn tiền thành công",
                fundSourceService.updateFundSourceAccount(id, request, adminId));
    }

    @PatchMapping("/fund-sources/{id}/status")
    @Operation(summary = "Chuyển trạng thái ACTIVE / INACTIVE cho tài khoản nguồn tiền")
    public ApiResponse<PlatformFundSourceAccountResponse> updateFundSourceStatus(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID id,
            @Valid @RequestBody FundSourceStatusUpdateRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Cập nhật trạng thái tài khoản nguồn thành công",
                fundSourceService.updateFundSourceStatus(id, request, adminId));
    }

    @GetMapping("/fund-sources/{id}/audits")
    @Operation(summary = "Lịch sử thay đổi cấu hình tài khoản nguồn tiền")
    public ApiResponse<List<PlatformFundSourceAccountAuditResponse>> getFundSourceAudits(@PathVariable UUID id) {
        return ApiResponse.success(fundSourceService.getFundSourceAudits(id));
    }

    @GetMapping("/fund-flows/summary")
    @Operation(summary = "Tổng hợp dòng tiền nguồn vào/ra, nghĩa vụ ví người dùng, ví hệ thống và trạng thái đối soát")
    public ApiResponse<FundFlowSummaryResponse> getFundFlowSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ApiResponse.success(fundSourceService.getFundFlowSummary(from, to));
    }

    @GetMapping("/fund-flows/transactions")
    @Operation(summary = "Danh sách phân trang lịch sử dòng tiền theo tài khoản nguồn")
    public ApiResponse<PageResponse<FundSourceTransactionResponse>> getFundFlowTransactions(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) FundFlowDirection direction,
            @RequestParam(required = false) FundSourceTransactionType transactionType,
            @RequestParam(required = false) UUID sourceAccountId,
            @RequestParam(required = false) UUID staffId,
            @RequestParam(required = false) String relatedRole,
            @RequestParam(required = false) FundReconciliationStatus reconciliationStatus,
            @RequestParam(required = false) UUID orderId,
            @RequestParam(required = false) UUID shipmentId,
            @RequestParam(required = false) UUID withdrawalId,
            @RequestParam(required = false) String bankName,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @ParameterObject Pageable pageable) {
        return ApiResponse.success(PageResponse.from(fundSourceService.getFundFlowTransactions(
                q, direction, transactionType, sourceAccountId, staffId, relatedRole,
                reconciliationStatus, orderId, shipmentId, withdrawalId, bankName, from, to, pageable)));
    }

    @GetMapping("/fund-flows/transactions/{id}")
    @Operation(summary = "Chi tiết giao dịch dòng tiền nguồn kèm lịch sử đối soát")
    public ApiResponse<FundSourceTransactionResponse> getFundFlowTransactionDetail(@PathVariable UUID id) {
        return ApiResponse.success(fundSourceService.getFundFlowTransactionDetail(id));
    }

    @GetMapping("/fund-flows/transactions/{id}/trace")
    @Operation(summary = "Truy vết toàn chuỗi dòng tiền theo mã giao dịch nguồn tiền")
    public ApiResponse<TransactionFlowTraceResponse> getFundFlowTransactionTrace(@PathVariable UUID id) {
        return ApiResponse.success(fundSourceService.getTransactionTrace(id));
    }

    @GetMapping("/fund-flows/orders/{orderId}/trace")
    @Operation(summary = "Truy vết toàn chuỗi dòng tiền theo mã đơn hàng")
    public ApiResponse<TransactionFlowTraceResponse> getOrderFinancialTrace(@PathVariable UUID orderId) {
        return ApiResponse.success(fundSourceService.getOrderFinancialTrace(orderId));
    }

    @GetMapping("/fund-flows/transactions/by-withdrawal/{withdrawalId}")
    @Operation(summary = "Truy vết giao dịch dòng tiền nguồn theo mã yêu cầu rút tiền")
    public ApiResponse<FundSourceTransactionResponse> getFundFlowTransactionByWithdrawal(@PathVariable UUID withdrawalId) {
        return ApiResponse.success(fundSourceService.getFundFlowTransactionByWithdrawalId(withdrawalId));
    }

    @PatchMapping("/fund-flows/transactions/{id}/reconciliation")
    @Operation(summary = "Admin cập nhật trạng thái đối soát thủ công cho giao dịch dòng tiền nguồn")
    public ApiResponse<FundSourceTransactionResponse> updateReconciliationStatus(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID id,
            @Valid @RequestBody FundReconciliationUpdateRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Cập nhật trạng thái đối soát thành công",
                fundSourceService.updateReconciliationStatus(id, request, adminId));
    }

    @PatchMapping("/fund-flows/transactions/{id}/source-account")
    @Operation(summary = "Admin gán bổ sung tài khoản nguồn cho giao dịch đang ở trạng thái NOT_RECORDED")
    public ApiResponse<FundSourceTransactionResponse> assignSourceAccount(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID id,
            @Valid @RequestBody FundSourceAssignAccountRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Gán tài khoản nguồn thành công",
                fundSourceService.assignSourceAccountToTransaction(id, request, adminId));
    }
}
