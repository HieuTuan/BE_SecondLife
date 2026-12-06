package com.secondlife.secondlife.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record SystemWalletLalamoveSettleRequest(
        @NotEmpty(message = "Danh sách vận đơn cần quyết toán không được để trống")
        @Size(max = 100, message = "Chỉ có thể quyết toán tối đa 100 vận đơn mỗi lần")
        @Schema(description = "Danh sách ID các vận đơn Lalamove đã giao xong cần quyết toán trừ quỹ cước")
        List<@NotNull UUID> shipmentIds,

        @NotBlank(message = "Mã chứng từ / hóa đơn thanh toán Lalamove không được để trống")
        @Size(max = 120, message = "Mã chứng từ không được vượt quá 120 ký tự")
        @Schema(description = "Mã bill, mã hóa đơn hoặc mã giao dịch chuyển khoản / nạp ví Lalamove")
        String settlementReference,

        @Schema(description = "ID chứng từ lalamove_payments đã ghi nhận trước (nếu có)")
        UUID lalamovePaymentId,

        @Size(max = 500, message = "Ghi chú không được vượt quá 500 ký tự")
        @Schema(description = "Ghi chú đối soát của Admin")
        String note
) {
}
