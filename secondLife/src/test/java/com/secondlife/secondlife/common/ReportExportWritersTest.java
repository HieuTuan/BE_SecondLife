package com.secondlife.secondlife.common;

import com.secondlife.secondlife.enums.ReportExportFormat;
import com.secondlife.secondlife.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportExportWritersTest {

    @Test
    void csvWriterIncludesUtf8BomEscapesQuotesAndGuardsFormulasWithoutBreakingNumbers() {
        byte[] bytes = CsvExportWriter.write(
                List.of("Tên", "Số tiền", "Ghi chú"),
                List.of(
                        List.of("Đơn \"A\"", new BigDecimal("1500000.00"), "=cmd|'/C calc'!A0"),
                        List.of("Hoàn cước", -50000, "-123"),
                        List.of("Cảnh báo", 0, "-SUM(A1:A2)")
                )
        );

        assertEquals((byte) 0xEF, bytes[0]);
        assertEquals((byte) 0xBB, bytes[1]);
        assertEquals((byte) 0xBF, bytes[2]);

        String text = new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        assertTrue(text.contains("\"Đơn \"\"A\"\"\",\"1500000\",\"'=cmd|'/C calc'!A0\""));
        assertTrue(text.contains("\"Hoàn cước\",\"-50000\",\"-123\""));
        assertTrue(text.contains("\"Cảnh báo\",\"0\",\"'-SUM(A1:A2)\""));
    }

    @Test
    void xlsxWriterProducesValidMultiSheetWorkbookAndStripsIllegalControlChars() throws Exception {
        byte[] bytes = new SimpleXlsxWriter()
                .addSheet("Tong_Quan:2026", List.of("Chỉ số", "Giá trị"), List.of(
                        List.of("GMV\u0001Test", new BigDecimal("2500000"))
                ))
                .addSheet("Chi_Tiet", List.of("Mã", "Ghi chú"), List.of(
                        List.of("ORD-1", "A & B < C")
                ))
                .toBytes();

        Set<String> entries = new HashSet<>();
        String workbookXml = "";
        String sheet1Xml = "";
        String sheet2Xml = "";
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries.add(entry.getName());
                String content = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                if ("xl/workbook.xml".equals(entry.getName())) {
                    workbookXml = content;
                } else if ("xl/worksheets/sheet1.xml".equals(entry.getName())) {
                    sheet1Xml = content;
                } else if ("xl/worksheets/sheet2.xml".equals(entry.getName())) {
                    sheet2Xml = content;
                }
            }
        }

        assertTrue(entries.contains("[Content_Types].xml"));
        assertTrue(entries.contains("xl/workbook.xml"));
        assertTrue(entries.contains("xl/styles.xml"));
        assertTrue(entries.contains("xl/worksheets/sheet1.xml"));
        assertTrue(entries.contains("xl/worksheets/sheet2.xml"));
        assertTrue(workbookXml.contains("Tong_Quan_2026"));
        assertTrue(workbookXml.contains("Chi_Tiet"));
        assertTrue(sheet1Xml.contains("<v>2500000</v>"));
        assertTrue(sheet1Xml.contains("GMVTest"));
        assertFalse(sheet1Xml.contains("\u0001"));
        assertTrue(sheet2Xml.contains("A &amp; B &lt; C"));
    }

    @Test
    void exportFormatParsesCsvAndExcelAliasesAndRejectsUnknown() {
        assertEquals(ReportExportFormat.CSV, ReportExportFormat.from(null));
        assertEquals(ReportExportFormat.CSV, ReportExportFormat.from("CSV"));
        assertEquals(ReportExportFormat.XLSX, ReportExportFormat.from("xlsx"));
        assertEquals(ReportExportFormat.XLSX, ReportExportFormat.from("excel"));
        assertThrows(BadRequestException.class, () -> ReportExportFormat.from("pdf"));
    }
}
