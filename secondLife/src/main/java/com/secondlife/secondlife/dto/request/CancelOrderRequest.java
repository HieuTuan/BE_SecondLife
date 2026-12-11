package com.secondlife.secondlife.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
public record CancelOrderRequest(@NotNull ReasonCode reasonCode,@NotBlank @Size(max=2000) String reason) {
    public enum ReasonCode { BUYER_REQUESTED, SELLER_OUT_OF_STOCK, SELLER_CANNOT_FULFILL }
}
