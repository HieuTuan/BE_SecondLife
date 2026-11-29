package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BankAccountRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9]{2,20}") String bankCode,
        @NotBlank @Size(max = 120) String bankName,
        @NotBlank @Pattern(regexp = "[0-9]{6,30}") String accountNumber,
        @NotBlank @Size(min = 2, max = 150) String accountHolderName
) {}
