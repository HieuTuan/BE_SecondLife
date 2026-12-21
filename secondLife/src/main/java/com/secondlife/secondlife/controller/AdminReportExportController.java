package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.dto.response.ReportExportPayload;
import com.secondlife.secondlife.enums.EscrowStatus;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.enums.ReportExportFormat;
import com.secondlife.secondlife.enums.SystemWalletFundCategory;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;
import com.secondlife.secondlife.service.AdminReportExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/admin/reports")
@RequiredArgsConstructor
@Tag(name = "Admin - Reports Export", description = "API xuất báo cáo hệ thống định dạng CSV và Excel (.xlsx)")
public class AdminReportExportController {

    private final AdminReportExportService reportExportService;

    @GetMapping("/overview/export")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ADMIN_RBAC_MANAGE')")
    @Operation(summary = "Xuất báo cáo tổng quan hệ thống (CSV hoặc Excel .xlsx nhiều sheet)")
    public ResponseEntity<byte[]> exportOverview(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) String periodLabel
    ) {
        return toFileResponse(reportExportService.exportOverviewReport(
                ReportExportFormat.from(format), from, to, periodLabel));
    }

    @GetMapping("/orders/export")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF') or hasAuthority('ADMIN_RBAC_MANAGE')")
    @Operation(summary = "Xuất danh sách đơn hàng toàn sàn (CSV hoặc Excel .xlsx)")
    public ResponseEntity<byte[]> exportOrders(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) EscrowStatus escrowStatus,
            @RequestParam(required = false) Boolean hasInspection,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        return toFileResponse(reportExportService.exportOrdersReport(
                ReportExportFormat.from(format), status, escrowStatus, hasInspection, search, from, to));
    }

    @GetMapping("/withdrawals/export")
    @PreAuthorize("(hasRole('STAFF') and hasAuthority('STAFF_DISPUTE_REVIEW')) or (hasRole('ADMIN') and hasAuthority('ADMIN_RBAC_MANAGE'))")
    @Operation(summary = "Xuất báo cáo lệnh rút tiền ví (CSV hoặc Excel .xlsx)")
    public ResponseEntity<byte[]> exportWithdrawals(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        return toFileResponse(reportExportService.exportWithdrawalsReport(
                ReportExportFormat.from(format), status, from, to));
    }

    @GetMapping("/system-wallet/export")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('STAFF') and (hasAuthority('STAFF_PAYOUT_REVIEW') or hasAuthority('STAFF_DISPUTE_REVIEW')))")
    @Operation(summary = "Xuất báo cáo sổ cái & số dư Ví hệ thống (CSV hoặc Excel .xlsx)")
    public ResponseEntity<byte[]> exportSystemWallet(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) SystemWalletTransactionType type,
            @RequestParam(required = false) SystemWalletFundCategory fundCategory,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        return toFileResponse(reportExportService.exportSystemWalletReport(
                ReportExportFormat.from(format), type, fundCategory, from, to));
    }

    @GetMapping("/inspections/export")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('INSPECTION_FEE_MANAGE') or hasAuthority('ADMIN_RBAC_MANAGE')")
    @Operation(summary = "Xuất báo cáo đơn kiểm định & đối soát phí (CSV hoặc Excel .xlsx)")
    public ResponseEntity<byte[]> exportInspections(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        return toFileResponse(reportExportService.exportInspectionsReport(
                ReportExportFormat.from(format), status, from, to));
    }

    private ResponseEntity<byte[]> toFileResponse(ReportExportPayload payload) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(payload.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(payload.fileName(), StandardCharsets.UTF_8)
                .build());
        headers.setCacheControl(CacheControl.noStore());
        return ResponseEntity.ok()
                .headers(headers)
                .body(payload.content());
    }
}
