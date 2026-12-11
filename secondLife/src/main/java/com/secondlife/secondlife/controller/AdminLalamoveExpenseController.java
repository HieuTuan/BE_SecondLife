package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.LalamovePaymentAllocateRequest;
import com.secondlife.secondlife.dto.request.LalamovePaymentCancelRequest;
import com.secondlife.secondlife.dto.request.LalamovePaymentCreateRequest;
import com.secondlife.secondlife.dto.response.LalamoveExpenseSummaryResponse;
import com.secondlife.secondlife.dto.response.LalamovePaymentResponse;
import com.secondlife.secondlife.dto.response.ShipmentExpenseItemResponse;
import com.secondlife.secondlife.enums.LalamovePaymentModel;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.AdminLalamoveExpenseService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/finance/lalamove")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') and (hasAuthority('ADMIN_COMMISSION_MANAGE') or hasAuthority('ADMIN_RBAC_MANAGE'))")
@Tag(name = "Admin - Lalamove Shipping Expense & Payments", description = "Quản lý chi phí vận chuyển Lalamove, ghi nhận thanh toán thực chi và phân bổ vận đơn")
public class AdminLalamoveExpenseController {

    private final AdminLalamoveExpenseService lalamoveExpenseService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/summary")
    @Operation(summary = "Tổng hợp chi phí vận chuyển Lalamove phát sinh, đã thanh toán thực tế và đã phân bổ")
    public ApiResponse<LalamoveExpenseSummaryResponse> getSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ApiResponse.success(lalamoveExpenseService.getLalamoveExpenseSummary(from, to));
    }

    @GetMapping("/shipments")
    @Operation(summary = "Danh sách phân trang chi phí từng vận đơn Lalamove và trạng thái đã/chưa thanh toán")
    public ApiResponse<PageResponse<ShipmentExpenseItemResponse>> getShipments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String leg,
            @RequestParam(required = false) String paymentState,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @ParameterObject Pageable pageable) {
        return ApiResponse.success(PageResponse.from(
                lalamoveExpenseService.getLalamoveShipments(status, leg, paymentState, q, from, to, pageable)));
    }

    @GetMapping("/payments")
    @Operation(summary = "Danh sách phân trang chứng từ thanh toán / nạp tiền Lalamove")
    public ApiResponse<PageResponse<LalamovePaymentResponse>> getPayments(
            @RequestParam(required = false) LalamovePaymentModel paymentModel,
            @RequestParam(required = false) UUID sourceAccountId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @ParameterObject Pageable pageable) {
        return ApiResponse.success(PageResponse.from(
                lalamoveExpenseService.getLalamovePayments(paymentModel, sourceAccountId, from, to, pageable)));
    }

    @PostMapping("/payments")
    @Operation(summary = "Ghi nhận khoản thanh toán / nạp ví Lalamove từ tài khoản nguồn và đồng bộ dòng tiền thực chi")
    public ApiResponse<LalamovePaymentResponse> recordPayment(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody LalamovePaymentCreateRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Ghi nhận thanh toán Lalamove thành công",
                lalamoveExpenseService.recordLalamovePayment(request, adminId));
    }

    @PostMapping("/payments/{paymentId}/allocations")
    @Operation(summary = "Phân bổ thêm chứng từ thanh toán Lalamove vào các vận đơn cụ thể")
    public ApiResponse<LalamovePaymentResponse> allocatePayment(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID paymentId,
            @Valid @RequestBody LalamovePaymentAllocateRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Phân bổ thanh toán Lalamove thành công",
                lalamoveExpenseService.allocateLalamovePayment(paymentId, request, adminId));
    }

    @PostMapping("/payments/{paymentId}/cancel")
    @Operation(summary = "Hủy chứng từ thanh toán Lalamove, giải phóng phân bổ vận đơn và đảo ngược dòng tiền thực chi")
    public ApiResponse<LalamovePaymentResponse> cancelPayment(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID paymentId,
            @RequestParam(required = false) String reason,
            @Valid @RequestBody(required = false) LalamovePaymentCancelRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        String effectiveReason = request != null && request.reason() != null && !request.reason().isBlank()
                ? request.reason()
                : reason;
        return ApiResponse.success("Hủy chứng từ thanh toán Lalamove thành công",
                lalamoveExpenseService.cancelLalamovePayment(paymentId, effectiveReason, adminId));
    }
}
