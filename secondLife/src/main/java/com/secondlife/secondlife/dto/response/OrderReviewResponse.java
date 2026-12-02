package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Builder
public record OrderReviewResponse(
    UUID id,
    UUID orderId,
    UUID buyerId,
    String buyerName,
    String buyerAvatar,
    UUID sellerId,
    String sellerName,
    UUID postId,
    String productTitle,
    String productImage,
    String conditionGrade,
    Integer rating,
    String comment,
    List<String> tags,
    List<String> photos,
    boolean verifiedPurchase,
    int editCount,
    int maxEdits,
    boolean canEdit,
    boolean canDelete,
    Long remainingEditSeconds,
    Instant deadline,
    Instant createdAt,
    Instant updatedAt
) {}
