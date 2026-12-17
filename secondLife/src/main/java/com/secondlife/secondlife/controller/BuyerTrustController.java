package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.dto.response.BuyerTrustStatusResponse;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.service.BuyerTrustService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/buyer/trust-status")
@RequiredArgsConstructor
@Tag(name = "Buyer - Trust & Anti-Spam Status", description = "Read buyer trust score, cooldown status, and active pending caps")
public class BuyerTrustController {

    private final BuyerTrustService buyerTrustService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping
    @Operation(summary = "Get current buyer trust score, cooldown status, and active pending limits")
    public ResponseEntity<ApiResponse<BuyerTrustStatusResponse>> getMyTrustStatus(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy trạng thái uy tín người mua thành công",
                buyerTrustService.getBuyerTrustStatus(userId)));
    }
}
