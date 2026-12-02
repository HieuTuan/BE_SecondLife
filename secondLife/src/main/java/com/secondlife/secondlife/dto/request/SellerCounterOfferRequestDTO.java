package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.UUID;

public record SellerCounterOfferRequestDTO(
    @NotNull(message = "Post ID is required")
    UUID postId,
    @NotNull(message = "Buyer ID is required")
    UUID buyerId,
    @NotNull(message = "Offered price is required")
    @Positive(message = "Offered price must be greater than 0")
    BigDecimal offeredPrice
) {
}
