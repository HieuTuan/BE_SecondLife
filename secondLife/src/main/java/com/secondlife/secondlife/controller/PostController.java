package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.MarketplaceListingFilter;
import com.secondlife.secondlife.dto.request.PostInitRequest;
import com.secondlife.secondlife.dto.request.PostSubmitRequest;
import com.secondlife.secondlife.dto.request.ReclassifyListingItemRequest;
import com.secondlife.secondlife.dto.request.SetListingPausedRequest;
import com.secondlife.secondlife.dto.request.UpdateDraftRequest;
import com.secondlife.secondlife.dto.response.MarketplaceListingResponse;
import com.secondlife.secondlife.dto.response.PostDto;
import com.secondlife.secondlife.dto.response.PostFinalizeResponse;
import com.secondlife.secondlife.dto.response.PostInitResponse;
import com.secondlife.secondlife.dto.response.PostSubmitResponse;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.MarketplaceListingService;
import com.secondlife.secondlife.service.PostService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/posts")
public class PostController {

    private final PostService postService;
    private final CurrentUserProvider currentUserProvider;
    private final MarketplaceListingService marketplaceListingService;

    public PostController(PostService postService, CurrentUserProvider currentUserProvider, MarketplaceListingService marketplaceListingService) {
        this.postService = postService;
        this.currentUserProvider = currentUserProvider;
        this.marketplaceListingService = marketplaceListingService;
    }

    @GetMapping
    public ApiResponse<Page<MarketplaceListingResponse>> listPosts(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID itemId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        return ApiResponse.success(marketplaceListingService.list(categoryId, itemId,
                PageRequest.of(safePage, safeSize, Sort.by("publishedAt").descending())));
    }

    @GetMapping("/search")
    @Operation(summary = "Search and filter active marketplace listings")
    public ApiResponse<Page<MarketplaceListingResponse>> searchPosts(
            @Valid @ModelAttribute MarketplaceListingFilter filter,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Sort order = switch (sort) {
            case "newest" -> Sort.by(Sort.Order.desc("publishedAt"));
            case "priceAsc" -> Sort.by(Sort.Order.asc("price"), Sort.Order.desc("publishedAt"));
            case "priceDesc" -> Sort.by(Sort.Order.desc("price"), Sort.Order.desc("publishedAt"));
            default -> throw new BadRequestException("Cách sắp xếp sản phẩm không hợp lệ");
        };
        return ApiResponse.success(marketplaceListingService.search(filter,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)),
                        order.and(Sort.by("id")))));
    }

    @GetMapping("/{postId}")
    public ApiResponse<MarketplaceListingResponse> getPostDetail(@PathVariable UUID postId) {
        return ApiResponse.success(marketplaceListingService.get(postId));
    }

    @PostMapping(value = "/init", consumes = "multipart/form-data")
    @PreAuthorize("hasAuthority('LISTING_CREATE_SELF')")
    public ResponseEntity<PostInitResponse> initPost(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @ModelAttribute PostInitRequest request) {

        UUID userId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(postService.initPost(userId, request));
    }

    @PostMapping("/finalize-chat/{sessionId}")
    @PreAuthorize("hasAuthority('LISTING_CREATE_SELF')")
    public ResponseEntity<PostFinalizeResponse> finalizeChat(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID sessionId,
            @RequestBody(required = false) Map<String, String> body) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        String message = body != null ? body.get("message") : null;
        return ResponseEntity.ok(postService.finalizeChatAndDescription(userId, sessionId, message));
    }

    @PostMapping("/regenerate-chat/{sessionId}")
    @PreAuthorize("hasAuthority('LISTING_CREATE_SELF')")
    public ResponseEntity<PostFinalizeResponse> regenerateChat(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID sessionId,
            @RequestBody(required = false) Map<String, String> body) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        String message = body != null ? body.get("message") : null;
        return ResponseEntity.ok(postService.regenerateChatAndDescription(userId, sessionId, message));
    }

    @PostMapping("/{postId}/suggest-title")
    @PreAuthorize("hasAuthority('LISTING_CREATE_SELF')")
    public ResponseEntity<Map<String, String>> suggestTitle(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID postId,
            @RequestBody(required = false) Map<String, String> body) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        String context = body != null ? body.get("context") : null;
        String title = postService.suggestTitle(userId, postId, context);
        return ResponseEntity.ok(Map.of("title", title));
    }

    @PostMapping("/submit/{postId}")
    @PreAuthorize("hasAuthority('LISTING_PUBLISH_SELF')")
    public ResponseEntity<PostSubmitResponse> submitPost(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID postId,
            @Valid @RequestBody PostSubmitRequest request) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(postService.submitPost(userId, postId, request));
    }

    @PostMapping("/{postId}/publish-inspected")
    @PreAuthorize("hasAuthority('LISTING_PUBLISH_SELF')")
    public ResponseEntity<PostDto> publishInspectedPost(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID postId) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(postService.publishInspectedPost(userId, postId));
    }

    @PostMapping("/{postId}/cancel-pending-inspection")
    @PreAuthorize("hasAuthority('LISTING_CREATE_SELF')")
    @Operation(summary = "Hủy bài đăng đang chờ kiểm định trước khi nộp phí hoặc khi yêu cầu kiểm định đã hết hạn/hủy")
    public ResponseEntity<PostDto> cancelPendingInspection(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID postId) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(postService.cancelPendingInspection(userId, postId));
    }

    @GetMapping("/my-posts")
    @PreAuthorize("hasAuthority('PROFILE_READ_SELF')")
    public ResponseEntity<PageResponse<PostDto>> getMyPosts(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            Pageable pageable) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(PageResponse.from(postService.getMyPosts(userId, pageable)));
    }


    @GetMapping("/my-posts/{postId}")
    @PreAuthorize("hasAuthority('PROFILE_READ_SELF')")
    @Operation(summary = "View your own listing details",
            description = "Returns the owner's listing in any status, including sold or non-public listings. "
                    + "Includes images and packed measurements (grams and centimeters). "
                    + "Returns 403 for another owner's listing and 404 when the listing does not exist.")
    public ResponseEntity<PostDto> getMyPostDetail(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID postId) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(postService.getMyPostDetail(userId, postId));
    }

    @PatchMapping("/my-posts/{postId}/availability")
    @PreAuthorize("hasAuthority('LISTING_CREATE_SELF')")
    @Operation(summary = "Tạm ngừng hoặc mở bán lại bài đăng của chính mình")
    public ResponseEntity<PostDto> setListingPaused(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID postId,
            @Valid @RequestBody SetListingPausedRequest request) {
        return ResponseEntity.ok(postService.setListingPaused(
                currentUserProvider.resolveUserId(principal), postId, request.paused()));
    }

    @PatchMapping("/my-posts/{postId}/item")
    @PreAuthorize("hasAuthority('LISTING_CREATE_SELF')")
    @Operation(summary = "Chọn lại loại cụ thể cho bài có Item cũ đã được tách; không đổi đơn đang giao dịch")
    public ResponseEntity<PostDto> reclassifyItem(@AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID postId, @Valid @RequestBody ReclassifyListingItemRequest request) {
        return ResponseEntity.ok(postService.reclassifyItem(currentUserProvider.resolveUserId(principal), postId, request.itemId()));
    }

    @PutMapping("/{postId}/draft")
    @PreAuthorize("hasAuthority('LISTING_CREATE_SELF')")
    public ResponseEntity<PostDto> updateDraft(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable UUID postId,
            @Valid @RequestBody UpdateDraftRequest request) {
        UUID userId = currentUserProvider.resolveUserId(userDetails);
        return ResponseEntity.ok(postService.updateDraft(userId, postId, request));
    }

}
