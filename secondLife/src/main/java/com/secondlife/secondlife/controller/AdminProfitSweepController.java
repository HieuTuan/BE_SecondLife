package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.ProfitSweepCancelRequest;
import com.secondlife.secondlife.dto.request.ProfitSweepCreateRequest;
import com.secondlife.secondlife.dto.response.ProfitSweepResponse;
import com.secondlife.secondlife.dto.response.ProfitSweepSummaryResponse;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.ProfitSweepService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/profit-sweeps")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') and (hasAuthority('ADMIN_COMMISSION_MANAGE') or hasAuthority('ADMIN_RBAC_MANAGE'))")
@Tag(name = "Admin - Profit Sweeps", description = "Kết chuyển lợi nhuận sàn sang tài khoản ngân hàng vận hành/công ty (OPERATING)")
public class AdminProfitSweepController {

    private final ProfitSweepService profitSweepService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/summary")
    @Operation(summary = "Tổng hợp lợi nhuận ròng, tổng đã kết chuyển và lợi nhuận khả dụng có thể kết chuyển")
    public ApiResponse<ProfitSweepSummaryResponse> getSummary() {
        return ApiResponse.success(profitSweepService.getSummary());
    }

    @GetMapping
    @Operation(summary = "Danh sách phân trang phiếu kết chuyển lợi nhuận")
    public ApiResponse<PageResponse<ProfitSweepResponse>> getSweeps(@ParameterObject Pageable pageable) {
        return ApiResponse.success(profitSweepService.getSweeps(pageable));
    }

    @PostMapping
    @Operation(summary = "Ghi nhận phiếu kết chuyển lợi nhuận từ tài khoản nguồn sang tài khoản OPERATING")
    public ApiResponse<ProfitSweepResponse> createSweep(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody ProfitSweepCreateRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Ghi nhận kết chuyển lợi nhuận thành công",
                profitSweepService.createSweep(request, adminId));
    }

    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Hủy phiếu kết chuyển lợi nhuận và đảo đồng bộ cặp bút toán nguồn tiền")
    public ApiResponse<ProfitSweepResponse> cancelSweep(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID id,
            @Valid @RequestBody ProfitSweepCancelRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success("Đã hủy phiếu kết chuyển lợi nhuận",
                profitSweepService.cancelSweep(id, request, adminId));
    }
}
