package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.dto.response.StaffFundSourceOptionResponse;
import com.secondlife.secondlife.service.FundSourceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/staff/fund-sources")
@RequiredArgsConstructor
@PreAuthorize("(hasRole('STAFF') and hasAuthority('STAFF_DISPUTE_REVIEW')) or (hasRole('ADMIN') and hasAuthority('ADMIN_RBAC_MANAGE'))")
@Tag(name = "Staff - Fund Sources", description = "Danh sách tối giản tài khoản nguồn đang hoạt động cho Staff chọn khi xác nhận chuyển khoản rút tiền")
public class StaffFundSourceController {

    private final FundSourceService fundSourceService;

    @GetMapping("/active")
    @Operation(summary = "Lấy danh sách tài khoản nguồn đang ACTIVE và được phép dùng cho Staff chuyển khoản rút tiền")
    public ApiResponse<List<StaffFundSourceOptionResponse>> getActiveStaffWithdrawalSources() {
        return ApiResponse.success(fundSourceService.getActiveStaffWithdrawalSources());
    }
}
