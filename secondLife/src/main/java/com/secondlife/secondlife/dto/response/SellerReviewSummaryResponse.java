package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.util.Map;
import java.util.UUID;

@Builder
public record SellerReviewSummaryResponse(
    UUID sellerId,
    double averageRating,
    long totalReviews,
    Map<Integer, Long> ratingCounts
) {}
