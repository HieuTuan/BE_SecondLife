package com.secondlife.secondlife.dto.request;

import com.secondlife.secondlife.enums.LalamovePaymentModel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LalamovePaymentCreateRequest(
        @NotNull(message = "Mô hình thanh toán Lalamove không được để trống")
        LalamovePaymentModel paymentModel,
        @NotNull(message = "Tài khoản nguồn chi trả không được để trống")
        UUID sourceAccountId,
        @NotNull(message = "Số tiền thanh toán không được để trống")
        @DecimalMin(value = "0.01", message = "Số tiền thanh toán phải lớn hơn 0")
        BigDecimal amount,
        @NotNull(message = "Ngày thanh toán không được để trống")
        Instant paymentDate,
        @Size(max = 120, message = "Nhãn tài khoản Lalamove tối đa 120 ký tự")
        String providerAccountLabel,
        @Size(max = 120, message = "Mã tham chiếu ngân hàng tối đa 120 ký tự")
        String externalBankReference,
        @Size(max = 120, message = "Số hóa đơn tối đa 120 ký tự")
        String invoiceNumber,
        @Size(max = 1000, message = "URL chứng từ tối đa 1000 ký tự")
        String evidenceUrl,
        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
        String note,
        @Valid
        List<LalamoveAllocationItemRequest> allocations
) {
}
