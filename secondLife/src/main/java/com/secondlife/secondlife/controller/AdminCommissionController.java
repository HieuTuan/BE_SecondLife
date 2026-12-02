package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.response.CommissionAuditResponse;
import com.secondlife.secondlife.dto.request.CommissionReasonRequest;
import com.secondlife.secondlife.dto.request.CommissionRuleRequest;
import com.secondlife.secondlife.dto.response.CommissionRuleResponse;
import com.secondlife.secondlife.dto.response.OrderCommissionResponse;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.CommissionService;
import com.secondlife.secondlife.service.SettlementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.UUID;

@RestController @RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMIN_COMMISSION_MANAGE')")
@Tag(name = "Admin - Commission", description = "Default commission for all products with optional fee limits. Rates are fractions; 0.05 means 5%.")
public class AdminCommissionController {
    private final CommissionService commissions;
    private final SettlementService settlements;
    private final CurrentUserProvider currentUser;

    public AdminCommissionController(CommissionService commissions,
                                     SettlementService settlements,
                                     CurrentUserProvider currentUser) {
        this.commissions = commissions;
        this.settlements = settlements;
        this.currentUser = currentUser;
    }

    @GetMapping("/commission-rules")
    public ApiResponse<PageResponse<CommissionRuleResponse>> list(@ParameterObject Pageable pageable) {
        return ApiResponse.success(PageResponse.from(commissions.list(safePage(pageable))));
    }
    @GetMapping("/commission-rules/{id}")
    public ApiResponse<CommissionRuleResponse> get(@PathVariable UUID id) { return ApiResponse.success(commissions.get(id)); }
    @PostMapping("/commission-rules")
    @Operation(summary = "Create a default commission policy with minimum and optional maximum fee")
    public ResponseEntity<ApiResponse<CommissionRuleResponse>> create(@AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody CommissionRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(commissions.create(currentUser.resolveUserId(user), request)));
    }
    @PutMapping("/commission-rules/{id}")
    @Operation(summary = "Update policy for future orders; existing order snapshots are unchanged")
    public ApiResponse<CommissionRuleResponse> update(@AuthenticationPrincipal CustomUserDetails user, @PathVariable UUID id,
            @Valid @RequestBody CommissionRuleRequest request) {
        return ApiResponse.success(commissions.update(currentUser.resolveUserId(user), id, request));
    }
    @PostMapping("/commission-rules/{id}/deactivate")
    @Operation(summary = "Disable policy for future orders; retain financial history")
    public ApiResponse<CommissionRuleResponse> deactivate(@AuthenticationPrincipal CustomUserDetails user, @PathVariable UUID id,
            @Valid @RequestBody CommissionReasonRequest request) {
        return ApiResponse.success(commissions.deactivate(currentUser.resolveUserId(user), id, request.reason()));
    }
    @GetMapping("/commission-rules/{id}/history")
    @Operation(summary = "Xem lịch sử thay đổi hoa hồng, mới nhất trước",
            description = "Trả về cấu hình trước/sau, người thực hiện, lý do và thời điểm UTC cho từng bản ghi.")
    public ApiResponse<PageResponse<CommissionAuditResponse>> history(@PathVariable UUID id, @ParameterObject Pageable pageable) {
        return ApiResponse.success(PageResponse.from(commissions.history(id, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()))));
    }
    @PostMapping("/orders/{orderId}/commission-snapshot")
    @Operation(summary = "Capture current policy for an unsettled legacy order missing a snapshot; requires an audit reason")
    public ApiResponse<OrderCommissionResponse> captureLegacy(@AuthenticationPrincipal CustomUserDetails user, @PathVariable UUID orderId,
            @Valid @RequestBody CommissionReasonRequest request) {
        return ApiResponse.success(settlements.captureLegacy(currentUser.resolveUserId(user), orderId, request.reason()));
    }
    private Pageable safePage(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }
}
