package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.dto.response.CreditPricingRuleResponse;
import com.secondlife.secondlife.dto.request.UpdateCreditPricingRequest;
import com.secondlife.secondlife.enums.CreditType;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.CreditPricingService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') and hasAuthority('ADMIN_PRICING_MANAGE')")
public class AdminCreditPricingController {
    private final CreditPricingService pricingService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/credit-pricing")
    public ResponseEntity<ApiResponse<List<CreditPricingRuleResponse>>> getPrices() {
        return ResponseEntity.ok(ApiResponse.success(pricingService.getAdminPrices()));
    }

    @PutMapping("/credit-pricing/{creditType}")
    @Operation(summary = "Configure a credit unit price",
            description = "Creates missing configuration or updates the existing price supplied by Admin.")
    public ResponseEntity<ApiResponse<CreditPricingRuleResponse>> updatePrice(
            @AuthenticationPrincipal CustomUserDetails admin,
            @PathVariable CreditType creditType,
            @Valid @RequestBody UpdateCreditPricingRequest request) {
        return ResponseEntity.ok(ApiResponse.success(pricingService.updatePrice(
                currentUserProvider.resolveUserId(admin), creditType, request)));
    }

}
