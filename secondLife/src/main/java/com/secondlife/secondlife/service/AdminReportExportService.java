package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.response.ReportExportPayload;
import com.secondlife.secondlife.enums.EscrowStatus;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.enums.ReportExportFormat;
import com.secondlife.secondlife.enums.SystemWalletFundCategory;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;

import java.time.Instant;

/**
 * Nghiệp vụ tổng hợp và kết xuất báo cáo quản trị ra tệp CSV / Excel (.xlsx).
 */
public interface AdminReportExportService {

    ReportExportPayload exportOverviewReport(
            ReportExportFormat format,
            Instant from,
            Instant to,
            String periodLabel
    );

    ReportExportPayload exportOrdersReport(
            ReportExportFormat format,
            OrderStatus status,
            EscrowStatus escrowStatus,
            Boolean hasInspection,
            String search,
            Instant from,
            Instant to
    );

    ReportExportPayload exportWithdrawalsReport(
            ReportExportFormat format,
            String status,
            Instant from,
            Instant to
    );

    ReportExportPayload exportSystemWalletReport(
            ReportExportFormat format,
            SystemWalletTransactionType type,
            SystemWalletFundCategory fundCategory,
            Instant from,
            Instant to
    );

    ReportExportPayload exportInspectionsReport(
            ReportExportFormat format,
            String status,
            Instant from,
            Instant to
    );
}
