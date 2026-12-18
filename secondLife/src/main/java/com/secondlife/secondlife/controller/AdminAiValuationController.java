package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.dto.request.BulkImportValuationReferencesRequest;
import com.secondlife.secondlife.dto.request.UpdateAiValuationPolicyRequest;
import com.secondlife.secondlife.dto.request.UpsertValuationMarketReferenceRequest;
import com.secondlife.secondlife.dto.response.AdminValuationAuditLogResponse;
import com.secondlife.secondlife.dto.response.AiValuationPolicyResponse;
import com.secondlife.secondlife.dto.response.ValuationMarketReferenceResponse;
import com.secondlife.secondlife.enums.ValuationPricingRegime;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.AiValuationPolicyService;
import com.secondlife.secondlife.service.ValuationMarketReferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/ai-valuation")
@RequiredArgsConstructor
@Tag(name = "Admin AI Valuation Governance", description = "Quản trị chính sách định giá AI Hybrid RAG, kho chuẩn giá & nhật ký kiểm toán")
public class AdminAiValuationController {

    private final AiValuationPolicyService policyService;
    private final ValuationMarketReferenceService referenceService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/policy")
    @PreAuthorize("hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Xem cấu hình chính sách định giá AI Hybrid RAG & chống Rate Limit")
    public ResponseEntity<ApiResponse<AiValuationPolicyResponse>> getPolicy() {
        return ResponseEntity.ok(ApiResponse.success("Lấy cấu hình định giá AI thành công", policyService.getPolicy()));
    }

    @PutMapping("/policy")
    @PreAuthorize("hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Cập nhật chính sách định giá AI Hybrid RAG & chống Rate Limit")
    public ResponseEntity<ApiResponse<AiValuationPolicyResponse>> updatePolicy(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody UpdateAiValuationPolicyRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Cập nhật chính sách định giá AI thành công",
                policyService.updatePolicy(adminId, request)));
    }

    @GetMapping("/references")
    @PreAuthorize("hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Danh sách kho chuẩn giá thị trường (RAG Knowledge Base)")
    public ResponseEntity<ApiResponse<Page<ValuationMarketReferenceResponse>>> listReferences(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID itemId,
            @RequestParam(required = false) ValuationPricingRegime regime,
            @RequestParam(defaultValue = "false") boolean activeOnly,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy danh sách chuẩn giá tham chiếu thành công",
                referenceService.searchAdmin(categoryId, itemId, regime, activeOnly, q,
                        PageRequest.of(Math.max(page, 0), safeSize))));
    }

    @PostMapping("/references")
    @PreAuthorize("hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Thêm mới chuẩn giá thị trường vào kho RAG")
    public ResponseEntity<ApiResponse<ValuationMarketReferenceResponse>> createReference(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody UpsertValuationMarketReferenceRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Thêm chuẩn giá tham chiếu thành công",
                referenceService.create(adminId, request)));
    }

    @PutMapping("/references/{id}")
    @PreAuthorize("hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Cập nhật chuẩn giá thị trường trong kho RAG")
    public ResponseEntity<ApiResponse<ValuationMarketReferenceResponse>> updateReference(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID id,
            @Valid @RequestBody UpsertValuationMarketReferenceRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Cập nhật chuẩn giá tham chiếu thành công",
                referenceService.update(adminId, id, request)));
    }

    @DeleteMapping("/references/{id}")
    @PreAuthorize("hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Xóa chuẩn giá thị trường khỏi kho RAG")
    public ResponseEntity<ApiResponse<Void>> deleteReference(@PathVariable UUID id) {
        referenceService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa chuẩn giá tham chiếu", null));
    }

    @PostMapping("/references/import")
    @PreAuthorize("hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Nhập nhanh hàng loạt chuẩn giá thị trường vào kho RAG")
    public ResponseEntity<ApiResponse<List<ValuationMarketReferenceResponse>>> bulkImportReferences(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody BulkImportValuationReferencesRequest request) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Đã nhập " + request.references().size() + " chuẩn giá tham chiếu",
                referenceService.bulkImport(adminId, request)));
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Nhật ký kiểm toán nguồn bằng chứng định giá AI")
    public ResponseEntity<ApiResponse<Page<AdminValuationAuditLogResponse>>> listAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy nhật ký kiểm toán định giá AI thành công",
                referenceService.listAuditLogs(PageRequest.of(Math.max(page, 0), safeSize))));
    }

    @PostMapping("/audit-logs/{estimateId}/promote-reference")
    @PreAuthorize("hasAuthority('ADMIN_CONFIG_MANAGE')")
    @Operation(summary = "Lưu kết quả định giá đã kiểm toán thành Chuẩn giá RAG nội bộ (Tầng 2)")
    public ResponseEntity<ApiResponse<ValuationMarketReferenceResponse>> promoteToReference(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID estimateId) {
        UUID adminId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Đã lưu thành chuẩn giá RAG nội bộ",
                referenceService.promoteAuditLogToReference(adminId, estimateId)));
    }
}
