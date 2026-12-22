package com.secondlife.secondlife.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Builder(toBuilder = true)
public record PostDto(
    UUID id,
    UUID categoryId,
    UUID itemId,
    String categoryName,
    String itemName,
    String title,
    String brand,
    String description,
    List<String> imageUrls,
    String status,
    Instant createdAt,
    Instant updatedAt,
    BigDecimal price,
    String itemCondition,
    String aiDescription,
    BigDecimal aiSuggestedPrice,
    String rejectionReason,
    @JsonInclude(JsonInclude.Include.NON_NULL) String reviewReason,
    Boolean listingCreditCharged,
    Integer shippingWeight,
    Integer shippingLength,
    Integer shippingWidth,
    Integer shippingHeight,
    SellerSummary user,
    @JsonInclude(JsonInclude.Include.NON_NULL) SellerActions sellerActions
) {

    public record SellerActions(boolean editContent, boolean updateShippingPackage, boolean reclassifyItem) {
    }

    @Builder
    public record SellerSummary(
        UUID id,
        String email,
        String fullName,
        String avatarUrl,
        String address
    ) {
    }
}
