package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProfitSweepCreateRequest(
        @NotNull(message = "Vui lòng chọn tài khoản nguồn xuất tiền")
        UUID fromSourceAccountId,

        @NotNull(message = "Vui lòng chọn tài khoản đích nhận lợi nhuận (OPERATING)")
        UUID toSourceAccountId,

        @NotNull(message = "Vui lòng nhập số tiền kết chuyển")
        @DecimalMin(value = "1", message = "Số tiền kết chuyển phải lớn hơn 0")
        BigDecimal amount,

        @NotBlank(message = "Vui lòng nhập mã giao dịch ngân hàng (FT / Bank Ref)")
        @Size(min = 3, max = 120, message = "Mã giao dịch ngân hàng cần từ 3 đến 120 ký tự")
        String bankTransactionRef,

        @Size(max = 1000, message = "Đường dẫn chứng từ tối đa 1000 ký tự")
        String evidenceUrl,

        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
        String note,

        Instant sweptAt
) {
}
