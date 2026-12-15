package com.secondlife.secondlife.common;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Tiện ích sinh nội dung CSV chuẩn UTF-8 kèm BOM để mở tiếng Việt chính xác trên Excel.
 */
public final class CsvExportWriter {

    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private CsvExportWriter() {
    }

    /**
     * Kết xuất bảng tiêu đề và các dòng dữ liệu thành mảng byte UTF-8 có BOM.
     */
    public static byte[] write(List<String> headers, List<List<Object>> rows) {
        StringBuilder builder = new StringBuilder(Math.max(256, rows.size() * 96));
        appendRow(builder, headers);
        for (List<Object> row : rows) {
            appendRow(builder, row);
        }
        byte[] body = builder.toString().getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[UTF8_BOM.length + body.length];
        System.arraycopy(UTF8_BOM, 0, result, 0, UTF8_BOM.length);
        System.arraycopy(body, 0, result, UTF8_BOM.length, body.length);
        return result;
    }

    private static void appendRow(StringBuilder builder, List<?> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(escapeCell(cells.get(i)));
        }
        builder.append("\r\n");
    }

    private static String escapeCell(Object rawValue) {
        if (rawValue == null) {
            return "\"\"";
        }
        String text = formatValue(rawValue);
        if (isSpreadsheetFormulaRisk(text, rawValue)) {
            text = "'" + text;
        }
        return '"' + text.replace("\"", "\"\"") + '"';
    }

    private static String formatValue(Object rawValue) {
        if (rawValue instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().scale() <= 0
                    ? decimal.toBigInteger().toString()
                    : decimal.toPlainString();
        }
        return String.valueOf(rawValue);
    }

    private static boolean isSpreadsheetFormulaRisk(String text, Object rawValue) {
        if (rawValue instanceof Number || text.isEmpty()) {
            return false;
        }
        char first = text.charAt(0);
        if (first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r') {
            return true;
        }
        // Giữ nguyên số âm dạng chuỗi nếu thực sự là số, chỉ chặn biểu thức bắt đầu bằng '-'
        if (first == '-') {
            return text.length() == 1 || !Character.isDigit(text.charAt(1));
        }
        return false;
    }
}
