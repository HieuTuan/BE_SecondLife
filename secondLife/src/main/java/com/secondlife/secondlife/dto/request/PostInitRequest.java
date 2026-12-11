package com.secondlife.secondlife.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

public record PostInitRequest(
    @NotNull
    UUID categoryId,
    UUID itemId,
    @Size(max = 120) String brand,
    // Optional mode: "ai" (default) or "manual"
    String model,
    @NotNull
    @Schema(description = "Product photos: 3–6 static JPEG/PNG/WebP files by default; <=10 MiB/file, short side >=600px. Limits are configurable.")
    List<MultipartFile> images,
    // Optional mode: "ai" (default) or "manual"
    String mode,
    @Min(1) Integer shippingWeight,
    @Min(1) Integer shippingLength,
    @Min(1) Integer shippingWidth,
    @Min(1) Integer shippingHeight
) {
    public PostInitRequest(
            UUID categoryId,
            UUID itemId,
            String brand,
            String model,
            List<MultipartFile> images,
            String mode) {
        this(categoryId, itemId, brand, model, images, mode, null, null, null, null);
    }
}

