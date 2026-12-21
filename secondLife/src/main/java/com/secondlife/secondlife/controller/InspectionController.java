package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.ConfirmInspectionPurchaseRequest;
import com.secondlife.secondlife.dto.request.InspectionAppealRequest;
import com.secondlife.secondlife.dto.request.InspectionBuyerRespondRequest;
import com.secondlife.secondlife.dto.request.InspectionBuyRequest;
import com.secondlife.secondlife.dto.request.InspectionQuoteRequest;
import com.secondlife.secondlife.dto.request.InspectionRejectPurchaseRequest;
import com.secondlife.secondlife.dto.request.InspectionSealScanRequest;
import com.secondlife.secondlife.dto.request.InspectionSellerRespondRequest;
import com.secondlife.secondlife.dto.request.PayInspectionReturnFeeRequest;
import com.secondlife.secondlife.dto.request.ShippingAddress;
import com.secondlife.secondlife.dto.response.InspectionCenterOptionResponse;
import com.secondlife.secondlife.dto.response.InspectionCheckInCodeResponse;
import com.secondlife.secondlife.dto.response.InspectionOrderResponse;
import com.secondlife.secondlife.dto.response.InspectionProposalContextResponse;
import com.secondlife.secondlife.dto.response.InspectionQuoteResponse;
import com.secondlife.secondlife.dto.response.InspectionReturnFeeResponse;
import com.secondlife.secondlife.dto.response.InspectionSealLogResponse;
import com.secondlife.secondlife.dto.response.InspectionSealVerificationResponse;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.InspectionEscrowService;
import com.secondlife.secondlife.service.InspectionFeeSettlementService;
import com.secondlife.secondlife.service.InspectionPricingService;
import com.secondlife.secondlife.service.InspectionService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inspection")
public class InspectionController {

    private final InspectionService inspectionService;
    private final InspectionPricingService pricingService;
    private final InspectionEscrowService escrowService;
    private final InspectionFeeSettlementService settlementService;
    private final CurrentUserProvider currentUserProvider;

    public InspectionController(InspectionService inspectionService,
                                InspectionPricingService pricingService,
                                InspectionEscrowService escrowService,
                                InspectionFeeSettlementService settlementService,
                                CurrentUserProvider currentUserProvider) {
        this.inspectionService = inspectionService;
        this.pricingService = pricingService;
        this.escrowService = escrowService;
        this.settlementService = settlementService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/quote")
    @Operation(summary = "Tính toán báo giá chi tiết kiểm định cho bài đăng (cả 2 gói Tại nhà và Tại trung tâm)")
    public ResponseEntity<InspectionQuoteResponse> getQuote(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody InspectionQuoteRequest request) {
        InspectionQuoteResponse quote = pricingService.quote(request);
        UUID viewerBuyerId = userDetails != null ? currentUserProvider.resolveUserId(userDetails) : null;
        InspectionQuoteResponse enriched = inspectionService.enrichQuoteProposalContext(quote, request.postId(), viewerBuyerId);
        return ResponseEntity.ok(enriched != null ? enriched : quote);
    }

    @GetMapping("/posts/{postId}/proposal-context")
    @Operation(summary = "Kiểm tra số đơn kiểm định đang hoạt động của buyer và các đề xuất cạnh tranh trên bài đăng")
    public ApiResponse<InspectionProposalContextResponse> getProposalContext(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID postId) {
        UUID viewerBuyerId = currentUserProvider.resolveUserId(userDetails);
        return ApiResponse.success(inspectionService.getProposalContext(postId, viewerBuyerId));
    }

    @GetMapping("/centers")
    @Operation(summary = "Danh sách trung tâm đang hoạt động để chọn khi lấy báo giá kiểm định")
    public ApiResponse<List<InspectionCenterOptionResponse>> centers() {
        return ApiResponse.success(pricingService.getAvailableCenters());
    }

    @PostMapping("/requests")
    @Operation(summary = "Người mua tạo yêu cầu mua hàng kèm kiểm định sản phẩm")
    public ResponseEntity<InspectionOrderResponse> requestInspection(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody InspectionBuyRequest request) {
        UUID buyerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(inspectionService.requestInspection(buyerId, request));
    }

    @PostMapping("/requests/{orderId}/respond")
    @Operation(summary = "Người bán phản hồi yêu cầu kiểm định (Đồng ý, Từ chối hoặc Đề xuất lại phương án chia phí)")
    public ResponseEntity<InspectionOrderResponse> respondInspection(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId,
            @Valid @RequestBody InspectionSellerRespondRequest request) {
        UUID sellerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(inspectionService.respondInspection(sellerId, orderId, request));
    }

    @PostMapping("/requests/{orderId}/buyer-respond")
    @Operation(summary = "Người mua phản hồi phương án đề xuất lại của người bán (Đồng ý hoặc Từ chối)")
    public ResponseEntity<InspectionOrderResponse> respondInspectionByBuyer(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId,
            @Valid @RequestBody InspectionBuyerRespondRequest request) {
        UUID buyerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(inspectionService.respondInspectionByBuyer(buyerId, orderId, request));
    }

    @PostMapping("/orders/{orderId}/pay-fee")
    @Operation(summary = "Người mua hoặc Người bán nộp phần phí kiểm định ký quỹ từ ví SecondLife trước paymentDeadline")
    public ResponseEntity<InspectionOrderResponse> payInspectionFee(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId,
            @RequestParam(required = false) UUID preListingQuoteId) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(preListingQuoteId == null
                ? escrowService.payInspectionFeeResponse(userId, orderId)
                : escrowService.payInspectionFeeResponse(userId, orderId, preListingQuoteId));
    }

    @PostMapping("/orders/{orderId}/check-in-code")
    @PreAuthorize("hasRole('SELLER')")
    @Operation(summary = "Người bán lấy mã check-in kiểm định tại nhà để KTV quét")
    public ResponseEntity<ApiResponse<InspectionCheckInCodeResponse>> homeCheckInCode(
            @AuthenticationPrincipal CustomUserDetails userDetails, @PathVariable UUID orderId) {
        UUID sellerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(inspectionService.getOrCreateHomeCheckInCode(sellerId, orderId)));
    }

    @GetMapping("/orders/{orderId}")
    @Operation(summary = "Xem chi tiết đơn kiểm định theo ID")
    public ResponseEntity<InspectionOrderResponse> getOrderById(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId) {
        UUID actorId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(inspectionService.getOrderById(actorId, orderId));
    }

    @GetMapping("/my-buyer-orders")
    @Operation(summary = "Người mua xem danh sách đơn mua có kiểm định của mình")
    public ResponseEntity<ApiResponse<PageResponse<InspectionOrderResponse>>> getMyBuyerOrders(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            Pageable pageable) {
        UUID buyerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                PageResponse.from(inspectionService.getBuyerOrders(buyerId, pageable))));
    }

    @GetMapping("/my-seller-orders")
    @Operation(summary = "Người bán xem danh sách đơn bán có kiểm định của mình")
    public ResponseEntity<ApiResponse<PageResponse<InspectionOrderResponse>>> getMySellerOrders(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            Pageable pageable) {
        UUID sellerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                PageResponse.from(inspectionService.getSellerOrders(sellerId, pageable))));
    }

    @PutMapping("/orders/{orderId}/delivery-address")
    @Operation(summary = "Người mua chọn địa chỉ nhận hàng sau khi kiểm định đạt")
    public ResponseEntity<InspectionOrderResponse> updatePurchaseDeliveryAddress(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId,
            @Valid @RequestBody ShippingAddress address) {
        UUID buyerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(inspectionService.updatePurchaseDeliveryAddress(buyerId, orderId, address));
    }

    @PostMapping("/orders/{orderId}/confirm-purchase")
    @Operation(summary = "Người mua thanh toán tiền hàng và ship cuối cùng sau khi sản phẩm kiểm định PASSED (trong vòng 6h)")
    public ResponseEntity<InspectionOrderResponse> confirmFinalPurchase(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId,
            @Valid @RequestBody(required = false) ConfirmInspectionPurchaseRequest request) {
        UUID buyerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(inspectionService.confirmFinalPurchase(buyerId, orderId, request));
    }

    @PostMapping(value = {"/orders/{orderId}/reject-purchase", "/orders/{orderId}/cancel-purchase"})
    @Operation(summary = "Người mua từ chối mua tiếp sau khi sản phẩm kiểm định PASSED")
    public ResponseEntity<InspectionOrderResponse> rejectFinalPurchase(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId,
            @RequestBody(required = false) InspectionRejectPurchaseRequest request) {
        UUID buyerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(inspectionService.rejectFinalPurchase(buyerId, orderId, request));
    }

    @PostMapping("/orders/{orderId}/appeal")
    @Operation(summary = "Người bán gửi khiếu nại kết quả kiểm định trong vòng 24 giờ")
    public ResponseEntity<ApiResponse<InspectionOrderResponse>> submitAppeal(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId,
            @Valid @RequestBody InspectionAppealRequest request) {
        UUID sellerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Gửi khiếu nại kết quả kiểm định thành công", inspectionService.submitAppeal(sellerId, orderId, request)));
    }

    @PostMapping("/orders/{orderId}/accept-failed")
    @Operation(summary = "Người bán chủ động chấp nhận kết quả FAILED sớm")
    public ResponseEntity<ApiResponse<InspectionOrderResponse>> acceptFailedResult(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId) {
        UUID sellerId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Đã xác nhận chấp nhận kết quả kiểm định không đạt", inspectionService.acceptFailedResult(sellerId, orderId)));
    }

    @GetMapping("/orders/{orderId}/return-fee")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Xem chi tiết đối soát và công nợ bù cước hoàn từ Hub về người bán")
    public ResponseEntity<ApiResponse<InspectionReturnFeeResponse>> getReturnFee(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId) {
        UUID actorId = currentUserProvider.resolveUserId(userDetails);
        boolean staff = SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(authority -> Set.of("ROLE_ADMIN", "ROLE_STAFF").contains(authority.getAuthority()));
        return ResponseEntity.ok(ApiResponse.success(
                settlementService.getReturnFee(actorId, staff, orderId)));
    }

    @PostMapping("/orders/{orderId}/return-fee/pay")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Người mua hoặc người bán nộp bổ sung công nợ cước hoàn từ ví")
    public ResponseEntity<ApiResponse<InspectionReturnFeeResponse>> payReturnFee(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID orderId,
            @Valid @RequestBody PayInspectionReturnFeeRequest request) {
        UUID actorId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Nộp bổ sung cước hoàn thành công",
                settlementService.payReturnFee(actorId, orderId, request.maxAmount())));
    }

    @GetMapping("/seal/{tamperSealId}")
    @Operation(summary = "Quét mã QR tra cứu và xác thực thông tin tem niêm phong")
    public ResponseEntity<ApiResponse<InspectionSealVerificationResponse>> getSealVerification(
            @PathVariable String tamperSealId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Xác thực tem niêm phong thành công", inspectionService.getSealVerification(tamperSealId)));
    }

    @PostMapping("/seal/scan")
    @Operation(summary = "Ghi nhận lịch sử các lần quét mã QR tem niêm phong (KTV, Shipper, Buyer)")
    public ResponseEntity<ApiResponse<InspectionSealLogResponse>> recordSealScan(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody InspectionSealScanRequest request) {
        UUID actorId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(ApiResponse.success(
                "Ghi nhận lần quét tem thành công", inspectionService.recordSealScan(actorId, request)));
    }
}
