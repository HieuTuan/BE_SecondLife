package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.response.OrderCommissionItemResponse;
import com.secondlife.secondlife.dto.response.OtherRevenueItemResponse;
import com.secondlife.secondlife.dto.response.RevenueCommissionSummaryResponse;
import com.secondlife.secondlife.service.AdminRevenueCommissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/finance/revenue-commission")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') and (hasAuthority('ADMIN_COMMISSION_MANAGE') or hasAuthority('ADMIN_RBAC_MANAGE'))")
@Tag(name = "Admin - Revenue & Commission Analytics", description = "Thống kê doanh thu nền tảng và hoa hồng theo đơn hàng, danh mục, người bán")
public class AdminRevenueCommissionController {

    private final AdminRevenueCommissionService revenueCommissionService;

    @GetMapping("/summary")
    @Operation(summary = "Tổng hợp doanh thu nền tảng, xu hướng theo ngày, phân tích danh mục và top người bán")
    public ApiResponse<RevenueCommissionSummaryResponse> getSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ApiResponse.success(revenueCommissionService.getRevenueCommissionSummary(from, to));
    }

    @GetMapping("/orders")
    @Operation(summary = "Danh sách phân trang hoa hồng từng đơn hàng / sản phẩm đã quyết toán")
    public ApiResponse<PageResponse<OrderCommissionItemResponse>> getOrderCommissions(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID sellerId,
            @RequestParam(required = false) UUID ruleId,
            @RequestParam(required = false) String q,
            @ParameterObject Pageable pageable) {
        return ApiResponse.success(PageResponse.from(
                revenueCommissionService.getOrderCommissionItems(from, to, categoryId, sellerId, ruleId, q, pageable)));
    }

    @GetMapping("/other-revenues")
    @Operation(summary = "Danh sách phân trang doanh thu khác (mua gói Topup Package & mua Credit lẻ)")
    public ApiResponse<PageResponse<OtherRevenueItemResponse>> getOtherRevenues(
            @RequestParam(required = false) String revenueType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @ParameterObject Pageable pageable) {
        return ApiResponse.success(PageResponse.from(
                revenueCommissionService.getOtherRevenueItems(revenueType, from, to, pageable)));
    }
}
