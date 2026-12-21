package com.secondlife.secondlife.common;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Trình tạo tệp Excel (.xlsx - Office Open XML) thuần JDK, không phụ thuộc thư viện ngoài.
 * Hỗ trợ nhiều sheet, freeze hàng tiêu đề, định dạng số tiền (#,##0) và lọc ký tự XML an toàn.
 */
public final class SimpleXlsxWriter {

    private static final int MAX_SHEET_NAME_LENGTH = 31;

    private final List<SheetData> sheets = new ArrayList<>();

    public SimpleXlsxWriter addSheet(String name, List<String> headers, List<List<Object>> rows) {
        String sanitizedName = sanitizeSheetName(name, sheets.size() + 1);
        sheets.add(new SheetData(sanitizedName, headers, rows));
        return this;
    }

    /**
     * Đóng gói toàn bộ các sheet thành tệp .xlsx hợp lệ dạng mảng byte.
     */
    public byte[] toBytes() {
        if (sheets.isEmpty()) {
            throw new IllegalStateException("Workbook phải có ít nhất 1 sheet");
        }
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream(8192);
             ZipOutputStream zip = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeEntry(zip, "[Content_Types].xml", buildContentTypesXml());
            writeEntry(zip, "_rels/.rels", buildRootRelsXml());
            writeEntry(zip, "xl/workbook.xml", buildWorkbookXml());
            writeEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml());
            writeEntry(zip, "xl/styles.xml", buildStylesXml());
            for (int i = 0; i < sheets.size(); i++) {
                writeEntry(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", buildSheetXml(sheets.get(i)));
            }
            zip.finish();
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("Không thể tạo tệp Excel (.xlsx)", ex);
        }
    }

    private void writeEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String buildContentTypesXml() {
        StringBuilder sb = new StringBuilder(512);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
          .append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
          .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
          .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
          .append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
          .append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 0; i < sheets.size(); i++) {
            sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i + 1)
              .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        }
        sb.append("</Types>");
        return sb.toString();
    }

    private String buildRootRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";
    }

    private String buildWorkbookXml() {
        StringBuilder sb = new StringBuilder(512);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
          .append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
          .append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
          .append("<sheets>");
        for (int i = 0; i < sheets.size(); i++) {
            sb.append("<sheet name=\"").append(escapeXml(sheets.get(i).name()))
              .append("\" sheetId=\"").append(i + 1)
              .append("\" r:id=\"rId").append(i + 1).append("\"/>");
        }
        sb.append("</sheets></workbook>");
        return sb.toString();
    }

    private String buildWorkbookRelsXml() {
        StringBuilder sb = new StringBuilder(512);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
          .append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 0; i < sheets.size(); i++) {
            sb.append("<Relationship Id=\"rId").append(i + 1)
              .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
              .append(i + 1).append(".xml\"/>");
        }
        sb.append("<Relationship Id=\"rId").append(sheets.size() + 1)
          .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
          .append("</Relationships>");
        return sb.toString();
    }

    private String buildStylesXml() {
        // Style index: 0 = mặc định, 1 = tiêu đề (#24263E chữ trắng đậm), 2 = chữ thường bọc dòng, 3 = số nguyên (#,##0), 4 = số thập phân (#,##0.##)
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<numFmts count=\"2\">"
                + "<numFmt numFmtId=\"164\" formatCode=\"#,##0\"/>"
                + "<numFmt numFmtId=\"165\" formatCode=\"#,##0.##\"/>"
                + "</numFmts>"
                + "<fonts count=\"2\">"
                + "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
                + "</fonts>"
                + "<fills count=\"3\">"
                + "<fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF24263E\"/></patternFill></fill>"
                + "</fills>"
                + "<borders count=\"2\">"
                + "<border><left/><right/><top/><bottom/><diagonal/></border>"
                + "<border>"
                + "<left style=\"thin\"><color rgb=\"FFE2E8F0\"/></left>"
                + "<right style=\"thin\"><color rgb=\"FFE2E8F0\"/></right>"
                + "<top style=\"thin\"><color rgb=\"FFE2E8F0\"/></top>"
                + "<bottom style=\"thin\"><color rgb=\"FFE2E8F0\"/></bottom>"
                + "<diagonal/>"
                + "</border>"
                + "</borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"5\">"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"left\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\"/></xf>"
                + "<xf numFmtId=\"165\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\"/></xf>"
                + "</cellXfs>"
                + "</styleSheet>";
    }

    private String buildSheetXml(SheetData sheet) {
        int colCount = sheet.headers().size();
        int[] widths = computeColumnWidths(sheet.headers(), sheet.rows(), colCount);

        StringBuilder sb = new StringBuilder(Math.max(1024, sheet.rows().size() * 160));
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
          .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
          .append("<sheetViews><sheetView workbookViewId=\"0\">")
          .append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>")
          .append("</sheetView></sheetViews>")
          .append("<cols>");
        for (int c = 0; c < colCount; c++) {
            sb.append("<col min=\"").append(c + 1).append("\" max=\"").append(c + 1)
              .append("\" width=\"").append(widths[c]).append("\" customWidth=\"1\"/>");
        }
        sb.append("</cols><sheetData>");

        // Hàng tiêu đề (row 1)
        appendRowXml(sb, 1, sheet.headers(), true);
        // Các hàng dữ liệu
        for (int r = 0; r < sheet.rows().size(); r++) {
            appendRowXml(sb, r + 2, sheet.rows().get(r), false);
        }
        sb.append("</sheetData>");
        if (colCount > 0) {
            int lastRow = Math.max(1, sheet.rows().size() + 1);
            sb.append("<autoFilter ref=\"A1:").append(columnLetter(colCount - 1)).append(lastRow).append("\"/>");
        }
        sb.append("</worksheet>");
        return sb.toString();
    }

    private void appendRowXml(StringBuilder sb, int rowIndex, List<?> cells, boolean header) {
        sb.append("<row r=\"").append(rowIndex).append("\"");
        if (header) {
            sb.append(" ht=\"24\" customHeight=\"1\"");
        }
        sb.append(">");
        for (int c = 0; c < cells.size(); c++) {
            String ref = columnLetter(c) + rowIndex;
            Object val = cells.get(c);
            if (!header && val instanceof Number num) {
                int style = isIntegralNumber(num) ? 3 : 4;
                sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\" t=\"n\"><v>")
                  .append(formatNumber(num)).append("</v></c>");
            } else {
                int style = header ? 1 : 2;
                String text = val == null ? "" : String.valueOf(val);
                sb.append("<c r=\"").append(ref).append("\" s=\"").append(style)
                  .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                  .append(escapeXml(text))
                  .append("</t></is></c>");
            }
        }
        sb.append("</row>");
    }

    private int[] computeColumnWidths(List<String> headers, List<List<Object>> rows, int colCount) {
        int[] widths = new int[colCount];
        for (int c = 0; c < colCount; c++) {
            widths[c] = Math.min(48, Math.max(12, headers.get(c).length() + 4));
        }
        int sampleLimit = Math.min(rows.size(), 250);
        for (int r = 0; r < sampleLimit; r++) {
            List<Object> row = rows.get(r);
            for (int c = 0; c < Math.min(colCount, row.size()); c++) {
                Object val = row.get(c);
                if (val != null) {
                    int len = String.valueOf(val).length() + 3;
                    if (len > widths[c]) {
                        widths[c] = Math.min(48, len);
                    }
                }
            }
        }
        return widths;
    }

    private boolean isIntegralNumber(Number num) {
        if (num instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().scale() <= 0;
        }
        return num instanceof Byte || num instanceof Short || num instanceof Integer || num instanceof Long;
    }

    private String formatNumber(Number num) {
        if (num instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().scale() <= 0
                    ? decimal.toBigInteger().toString()
                    : decimal.toPlainString();
        }
        return String.valueOf(num);
    }

    private String sanitizeSheetName(String rawName, int index) {
        String candidate = (rawName == null || rawName.isBlank()) ? "Sheet" + index : rawName.trim();
        candidate = candidate.replaceAll("[\\\\/?*\\[\\]:]", "_");
        if (candidate.length() > MAX_SHEET_NAME_LENGTH) {
            candidate = candidate.substring(0, MAX_SHEET_NAME_LENGTH);
        }
        return candidate;
    }

    private String columnLetter(int index) {
        StringBuilder sb = new StringBuilder();
        int current = index;
        while (current >= 0) {
            sb.insert(0, (char) ('A' + (current % 26)));
            current = (current / 26) - 1;
        }
        return sb.toString();
    }

    private String escapeXml(String input) {
        StringBuilder sb = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            // Loại bỏ ký tự điều khiển không hợp lệ trong XML 1.0
            if (ch < 0x20 && ch != '\t' && ch != '\n' && ch != '\r') {
                continue;
            }
            switch (ch) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&apos;");
                default -> sb.append(ch);
            }
        }
        return sb.toString();
    }

    private record SheetData(String name, List<String> headers, List<List<Object>> rows) {
    }
}
