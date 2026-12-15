package com.secondlife.secondlife.dto.response;

/**
 * Payload nhị phân trả về cho API tải xuống báo cáo CSV/Excel.
 */
public record ReportExportPayload(
        byte[] content,
        String fileName,
        String contentType
) {
}
