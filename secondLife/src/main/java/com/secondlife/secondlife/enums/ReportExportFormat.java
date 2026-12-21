package com.secondlife.secondlife.enums;

import com.secondlife.secondlife.exception.BadRequestException;

import java.util.Locale;

/**
 * Định dạng tệp báo cáo hỗ trợ xuất từ hệ thống quản trị.
 */
public enum ReportExportFormat {
    CSV("csv", "text/csv; charset=UTF-8"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final String extension;
    private final String contentType;

    ReportExportFormat(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String extension() {
        return extension;
    }

    public String contentType() {
        return contentType;
    }

    /**
     * Chuẩn hóa tham số định dạng từ query string (mặc định CSV khi bỏ trống).
     */
    public static ReportExportFormat from(String rawFormat) {
        if (rawFormat == null || rawFormat.isBlank()) {
            return CSV;
        }
        String normalized = rawFormat.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "csv" -> CSV;
            case "xlsx", "excel" -> XLSX;
            default -> throw new BadRequestException(
                    "Định dạng xuất báo cáo không hợp lệ: '" + rawFormat + "'. Chỉ hỗ trợ 'csv' hoặc 'xlsx'.");
        };
    }
}
