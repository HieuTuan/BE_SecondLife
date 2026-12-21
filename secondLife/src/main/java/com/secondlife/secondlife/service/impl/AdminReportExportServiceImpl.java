package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.common.CsvExportWriter;
import com.secondlife.secondlife.common.SimpleXlsxWriter;
import com.secondlife.secondlife.dto.response.AdminOrderResponse;
import com.secondlife.secondlife.dto.response.AdminOrderStatsResponse;
import com.secondlife.secondlife.dto.response.ReportExportPayload;
import com.secondlife.secondlife.dto.response.SystemWalletResponse;
import com.secondlife.secondlife.dto.response.SystemWalletTransactionResponse;
import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.entity.WalletWithdrawal;
import com.secondlife.secondlife.enums.AccountStatus;
import com.secondlife.secondlife.enums.EscrowStatus;
import com.secondlife.secondlife.enums.InspectionOrderType;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.enums.ReportExportFormat;
import com.secondlife.secondlife.enums.SellerVerificationStatus;
import com.secondlife.secondlife.enums.SystemWalletFundCategory;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.SellerVerificationRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.repository.WalletWithdrawalRepository;
import com.secondlife.secondlife.service.AdminOrderService;
import com.secondlife.secondlife.service.AdminReportExportService;
import com.secondlife.secondlife.service.SystemWalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class AdminReportExportServiceImpl implements AdminReportExportService {

    private static final int EXPORT_PAGE_SIZE = 500;
    private static final int MAX_EXPORT_ROWS = 10_000;
    private static final Instant MIN_BOUND = Instant.EPOCH;
    private static final Instant MAX_BOUND = Instant.parse("2100-01-01T00:00:00Z");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(VN_ZONE);
    private static final DateTimeFormatter FILE_DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(VN_ZONE);

    private static final List<String> OVERVIEW_HEADERS = List.of(
            "NHÓM CHỈ SỐ", "TÊN CHỈ SỐ BÁO CÁO (DATABASE)", "GIÁ TRỊ THỰC TẾ", "GHI CHÚ / ĐƠN VỊ"
    );

    private static final List<String> ORDER_HEADERS = List.of(
            "Mã đơn hàng", "Sản phẩm", "Người mua", "Email người mua", "Người bán", "Email người bán",
            "Giá chốt (VND)", "Phí vận chuyển (VND)", "Tổng thanh toán (VND)", "Phương thức",
            "Trạng thái đơn", "Trạng thái Escrow", "Có kiểm định", "Trạng thái kiểm định",
            "Ngày tạo", "Ngày thanh toán", "Ngày giao hàng"
    );

    private static final List<String> WITHDRAWAL_HEADERS = List.of(
            "Mã yêu cầu", "UUID", "Người yêu cầu", "Email", "Số tiền (VND)",
            "Ngân hàng", "Mã ngân hàng", "Số tài khoản", "Chủ tài khoản",
            "Trạng thái", "Mã giao dịch NH", "Ngày tạo", "Ngày chuyển khoản", "Ngày hoàn tất", "Ghi chú"
    );

    private static final List<String> WALLET_TX_HEADERS = List.of(
            "ID bút toán", "Mã phân loại", "Loại giao dịch", "Nhóm quỹ", "Thao tác",
            "Biến động Escrow (VND)", "Biến động Ship (VND)", "Biến động Doanh thu (VND)",
            "Tổng biến động (VND)", "Cước hãng VC (VND)", "Chi phí chưa bù (VND)",
            "Dư Escrow sau (VND)", "Dư Ship sau (VND)", "Dư Doanh thu sau (VND)",
            "Mã đơn hàng", "Mã kiểm định", "Mã vận đơn Lalamove", "Tham chiếu quyết toán", "Ghi chú", "Thời gian"
    );

    private static final List<String> INSPECTION_HEADERS = List.of(
            "Mã kiểm định", "Mã đơn hàng", "Sản phẩm", "Người mua", "Người bán",
            "Kỹ thuật viên", "Trung tâm kiểm định", "Phạm vi", "Hình thức", "Trạng thái",
            "Bên trả phí", "Phí kiểm định (VND)", "Phí ship (VND)", "Phí di chuyển (VND)",
            "Dự phòng hoàn hàng (VND)", "Phần phí người mua (VND)", "Phần phí người bán (VND)",
            "Điểm đánh giá", "Xếp hạng tình trạng", "Ngày tạo", "Ngày quyết toán"
    );

    private final AdminOrderService adminOrderService;
    private final SystemWalletService systemWalletService;
    private final WalletWithdrawalRepository withdrawalRepository;
    private final InspectionOrderRepository inspectionOrderRepository;
    private final UserRepository userRepository;
    private final PostRepository postRepository;
    private final SellerVerificationRepository sellerVerificationRepository;

    @Override
    @Transactional(readOnly = true)
    public ReportExportPayload exportOverviewReport(
            ReportExportFormat format,
            Instant from,
            Instant to,
            String periodLabel
    ) {
        validateDateRange(from, to);

        SystemWalletResponse wallet = systemWalletService.getWallet();
        AdminOrderStatsResponse orderStats = adminOrderService.getAdminOrderStats();
        List<AdminOrderResponse> periodOrders = collectAdminOrders(null, null, null, null, from, to);
        List<SystemWalletTransactionResponse> periodWalletTxs = collectWalletTransactions(null, null, from, to);
        List<WalletWithdrawal> periodWithdrawals = collectWithdrawals(null, from, to);
        List<InspectionOrder> periodInspections = collectInspections(null, from, to);

        List<List<Object>> overviewRows = buildOverviewRows(
                wallet, orderStats, periodOrders, periodWalletTxs, periodWithdrawals, periodInspections, from, to, periodLabel);

        String baseName = "bao_cao_tong_quan_secondlife_" + FILE_DATE_FMT.format(Instant.now());
        if (format == ReportExportFormat.CSV) {
            return buildCsvPayload(baseName, OVERVIEW_HEADERS, overviewRows);
        }

        SimpleXlsxWriter workbook = new SimpleXlsxWriter()
                .addSheet("Tong_Quan_He_Thong", OVERVIEW_HEADERS, overviewRows)
                .addSheet("Don_Hang", ORDER_HEADERS, mapOrderRows(periodOrders))
                .addSheet("Vi_He_Thong", WALLET_TX_HEADERS, mapWalletTxRows(periodWalletTxs))
                .addSheet("Rut_Tien_Vi", WITHDRAWAL_HEADERS, mapWithdrawalRows(periodWithdrawals))
                .addSheet("Kiem_Dinh", INSPECTION_HEADERS, mapInspectionRows(periodInspections));
        return new ReportExportPayload(workbook.toBytes(), baseName + ".xlsx", format.contentType());
    }

    @Override
    @Transactional(readOnly = true)
    public ReportExportPayload exportOrdersReport(
            ReportExportFormat format,
            OrderStatus status,
            EscrowStatus escrowStatus,
            Boolean hasInspection,
            String search,
            Instant from,
            Instant to
    ) {
        validateDateRange(from, to);
        List<AdminOrderResponse> rows = collectAdminOrders(status, escrowStatus, hasInspection, search, from, to);
        return buildTabularPayload(
                "bao_cao_don_hang_secondlife_" + FILE_DATE_FMT.format(Instant.now()),
                "Don_Hang",
                format,
                ORDER_HEADERS,
                mapOrderRows(rows)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public ReportExportPayload exportWithdrawalsReport(
            ReportExportFormat format,
            String status,
            Instant from,
            Instant to
    ) {
        validateDateRange(from, to);
        String normalizedStatus = (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status.trim()))
                ? null
                : status.trim();
        List<WalletWithdrawal> rows = collectWithdrawals(normalizedStatus, from, to);
        return buildTabularPayload(
                "bao_cao_rut_tien_secondlife_" + FILE_DATE_FMT.format(Instant.now()),
                "Rut_Tien_Vi",
                format,
                WITHDRAWAL_HEADERS,
                mapWithdrawalRows(rows)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public ReportExportPayload exportSystemWalletReport(
            ReportExportFormat format,
            SystemWalletTransactionType type,
            SystemWalletFundCategory fundCategory,
            Instant from,
            Instant to
    ) {
        validateDateRange(from, to);
        SystemWalletResponse wallet = systemWalletService.getWallet();
        List<SystemWalletTransactionResponse> txs = collectWalletTransactions(type, fundCategory, from, to);
        List<List<Object>> txRows = mapWalletTxRows(txs);

        String baseName = "bao_cao_vi_he_thong_secondlife_" + FILE_DATE_FMT.format(Instant.now());
        if (format == ReportExportFormat.CSV) {
            return buildCsvPayload(baseName, WALLET_TX_HEADERS, txRows);
        }

        List<String> summaryHeaders = List.of("Quỹ / Chỉ số Ví hệ thống", "Số dư / Giá trị (VND)", "Ghi chú");
        List<List<Object>> summaryRows = List.of(
                List.of("Escrow đang giữ (heldBalance)", zeroIfNull(wallet.heldBalance()), "Số dư ký quỹ hiện tại"),
                List.of("Trong đó: Quỹ giữ kiểm định (inspectionHeldBalance)", zeroIfNull(wallet.inspectionHeldBalance()), "Phần cọc/phí kiểm định chưa quyết toán"),
                List.of("Quỹ vận chuyển (shippingBalance)", zeroIfNull(wallet.shippingBalance()), "Số dư thu hộ & cước vận chuyển"),
                List.of("Quỹ doanh thu sàn (revenueBalance)", zeroIfNull(wallet.revenueBalance()), "Doanh thu tích lũy của sàn"),
                List.of("Tổng số dư Ví hệ thống (totalBalance)", zeroIfNull(wallet.totalBalance()), "Tổng cộng 3 quỹ"),
                List.of("Hoa hồng đơn hàng (orderCommissionRevenueBalance)", zeroIfNull(wallet.orderCommissionRevenueBalance()), "Doanh thu hoa hồng quyết toán đơn"),
                List.of("Doanh thu gói nạp & credit (packageRevenueBalance)", zeroIfNull(wallet.packageRevenueBalance()), "Doanh thu gói tin & credit"),
                List.of("Tổng đã chi Trung tâm kiểm định (totalHubPaid)", zeroIfNull(wallet.totalHubPaid()), "Đã thanh toán cho các Hub"),
                List.of("Chi phí chưa bù (totalUnfundedExpense)", zeroIfNull(wallet.totalUnfundedExpense()), "Phát sinh cước vượt dự phòng"),
                List.of("Lợi nhuận ròng ước tính (estimatedNetProfit)", zeroIfNull(wallet.estimatedNetProfit()), "Cập nhật lúc: " + formatInstant(wallet.updatedAt()))
        );

        SimpleXlsxWriter workbook = new SimpleXlsxWriter()
                .addSheet("Tong_Hop_Vi", summaryHeaders, summaryRows)
                .addSheet("So_Cai_Giao_Dich", WALLET_TX_HEADERS, txRows);
        return new ReportExportPayload(workbook.toBytes(), baseName + ".xlsx", format.contentType());
    }

    @Override
    @Transactional(readOnly = true)
    public ReportExportPayload exportInspectionsReport(
            ReportExportFormat format,
            String status,
            Instant from,
            Instant to
    ) {
        validateDateRange(from, to);
        String normalizedStatus = (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status.trim()))
                ? null
                : status.trim();
        List<InspectionOrder> rows = collectInspections(normalizedStatus, from, to);
        return buildTabularPayload(
                "bao_cao_kiem_dinh_secondlife_" + FILE_DATE_FMT.format(Instant.now()),
                "Don_Kiem_Dinh",
                format,
                INSPECTION_HEADERS,
                mapInspectionRows(rows)
        );
    }

    private ReportExportPayload buildTabularPayload(
            String baseName,
            String sheetName,
            ReportExportFormat format,
            List<String> headers,
            List<List<Object>> rows
    ) {
        if (format == ReportExportFormat.CSV) {
            return buildCsvPayload(baseName, headers, rows);
        }
        byte[] content = new SimpleXlsxWriter().addSheet(sheetName, headers, rows).toBytes();
        return new ReportExportPayload(content, baseName + ".xlsx", format.contentType());
    }

    private ReportExportPayload buildCsvPayload(String baseName, List<String> headers, List<List<Object>> rows) {
        byte[] content = CsvExportWriter.write(headers, rows);
        return new ReportExportPayload(content, baseName + ".csv", ReportExportFormat.CSV.contentType());
    }

    private List<List<Object>> buildOverviewRows(
            SystemWalletResponse wallet,
            AdminOrderStatsResponse globalOrderStats,
            List<AdminOrderResponse> orders,
            List<SystemWalletTransactionResponse> walletTxs,
            List<WalletWithdrawal> withdrawals,
            List<InspectionOrder> inspections,
            Instant from,
            Instant to,
            String periodLabel
    ) {
        boolean filtered = from != null || to != null;
        String effectivePeriod = (periodLabel != null && !periodLabel.isBlank())
                ? periodLabel.trim()
                : (filtered ? formatInstant(from) + " -> " + formatInstant(to) : "Toàn thời gian");

        long totalOrders = filtered ? orders.size() : globalOrderStats.totalOrders();
        long completedOrders = filtered
                ? orders.stream().filter(o -> o.status() == OrderStatus.COMPLETED).count()
                : globalOrderStats.completedOrders();
        long activeProcessingOrders = filtered
                ? orders.stream().filter(o -> o.status() == OrderStatus.CONFIRMED || o.status() == OrderStatus.PROCESSING).count()
                : (globalOrderStats.confirmedOrders() + globalOrderStats.processingOrders());
        long shippingOrders = filtered
                ? orders.stream().filter(o -> o.status() == OrderStatus.SHIPPED || o.status() == OrderStatus.DELIVERED).count()
                : (globalOrderStats.shippingOrders() + globalOrderStats.deliveredOrders());
        long cancelledOrders = filtered
                ? orders.stream().filter(o -> o.status() == OrderStatus.CANCELLED).count()
                : globalOrderStats.cancelledOrders();
        long ordersWithInspection = filtered
                ? orders.stream().filter(AdminOrderResponse::hasInspection).count()
                : globalOrderStats.withInspectionCount();

        BigDecimal gmv = filtered
                ? orders.stream()
                        .filter(o -> o.status() != OrderStatus.CANCELLED && o.finalPrice() != null)
                        .map(AdminOrderResponse::finalPrice)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                : zeroIfNull(globalOrderStats.totalGmv());

        BigDecimal platformRevenue = filtered
                ? walletTxs.stream()
                        .map(SystemWalletTransactionResponse::revenueDelta)
                        .filter(val -> val != null && val.signum() > 0)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                : zeroIfNull(wallet.revenueBalance());

        BigDecimal releasedToSeller = walletTxs.stream()
                .filter(tx -> tx.type() == SystemWalletTransactionType.SETTLEMENT && tx.heldDelta() != null && tx.heldDelta().signum() < 0)
                .map(tx -> tx.heldDelta().abs())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal refundedToBuyer = walletTxs.stream()
                .filter(tx -> tx.type() == SystemWalletTransactionType.REFUND && tx.heldDelta() != null && tx.heldDelta().signum() < 0)
                .map(tx -> tx.heldDelta().abs())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Set<String> pendingStatuses = Set.of("PENDING", "PROCESSING", "TRANSFER_FAILED");
        Set<String> settledStatuses = Set.of("COMPLETED", "TRANSFERRED_AWAITING_REVIEW");

        long pendingWithdrawals = withdrawals.stream().filter(w -> pendingStatuses.contains(w.getStatus())).count();
        BigDecimal pendingWithdrawalAmount = withdrawals.stream()
                .filter(w -> pendingStatuses.contains(w.getStatus()))
                .map(w -> zeroIfNull(w.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long completedWithdrawals = withdrawals.stream().filter(w -> settledStatuses.contains(w.getStatus())).count();
        BigDecimal completedWithdrawalAmount = withdrawals.stream()
                .filter(w -> settledStatuses.contains(w.getStatus()))
                .map(w -> zeroIfNull(w.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long atCenterCount = inspections.stream().filter(i -> i.getOrderType() == InspectionOrderType.AT_CENTER).count();
        long atHomeCount = inspections.stream().filter(i -> i.getOrderType() == InspectionOrderType.AT_HOME).count();
        long passedInspections = inspections.stream().filter(i -> Set.of("PASSED", "DELIVERING_TO_BUYER", "COMPLETED").contains(i.getStatus())).count();
        long failedInspections = inspections.stream().filter(i -> "FAILED".equals(i.getStatus())).count();
        BigDecimal heldReturnReserve = inspections.stream()
                .filter(i -> !"COMPLETED".equals(i.getStatus()) && !"CANCELLED".equals(i.getStatus()) && !"PAYMENT_EXPIRED".equals(i.getStatus()))
                .map(i -> zeroIfNull(i.getReturnShippingReserveFee()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long totalUsers = userRepository.count();
        long activeUsers = userRepository.countByAccountStatus(AccountStatus.ACTIVE);
        long totalSellers = userRepository.countByRoleCode("SELLER");
        long ekycApproved = sellerVerificationRepository.countByStatus(SellerVerificationStatus.APPROVED);
        long ekycPending = sellerVerificationRepository.countByStatusIn(List.of(
                SellerVerificationStatus.SUBMITTED,
                SellerVerificationStatus.EKYC_PENDING,
                SellerVerificationStatus.NEEDS_REVIEW
        ));
        long ekycTotal = sellerVerificationRepository.count();

        long officialPosts = postRepository.countByStatusNot("DRAFT");
        long activePosts = postRepository.countByStatus("ACTIVE");

        List<List<Object>> rows = new ArrayList<>();
        rows.add(List.of("THÔNG TIN CHUNG", "Thời điểm xuất báo cáo", formatInstant(Instant.now()), "Kỳ lọc: " + effectivePeriod));
        rows.add(List.of("THÔNG TIN CHUNG", "Nguồn dữ liệu", "PostgreSQL Database (Server Export)", "Số dư ví và ký quỹ là số dư thực tế hiện tại"));

        rows.add(List.of("TÀI CHÍNH & DOANH THU", "Tổng giá trị giao dịch toàn sàn (GMV)", gmv, "VND"));
        rows.add(List.of("TÀI CHÍNH & DOANH THU", "Số dư hiện tại của ví hệ thống (System Wallet)", zeroIfNull(wallet.totalBalance()), "VND"));
        rows.add(List.of("TÀI CHÍNH & DOANH THU", "Tiền ký quỹ đang giữ hiện tại (Escrow Held)", zeroIfNull(wallet.heldBalance()), "VND"));
        rows.add(List.of("TÀI CHÍNH & DOANH THU", "Số dư hiện tại của quỹ vận chuyển (Shipping Balance)", zeroIfNull(wallet.shippingBalance()), "VND"));
        rows.add(List.of("TÀI CHÍNH & DOANH THU", "Doanh thu sàn (Platform Revenue)", platformRevenue, "VND"));
        rows.add(List.of("TÀI CHÍNH & DOANH THU", "Tổng tiền đã giải ngân cho Người bán", releasedToSeller, "VND"));
        rows.add(List.of("TÀI CHÍNH & DOANH THU", "Tổng tiền đã hoàn trả Người mua", refundedToBuyer, "VND"));

        rows.add(List.of("RÚT TIỀN NGÂN HÀNG", "Số yêu cầu rút tiền chờ xử lý", pendingWithdrawals, "Tổng tiền: " + pendingWithdrawalAmount + " VND"));
        rows.add(List.of("RÚT TIỀN NGÂN HÀNG", "Số lệnh rút tiền đã chuyển / hoàn tất", completedWithdrawals, "Tổng tiền: " + completedWithdrawalAmount + " VND"));

        rows.add(List.of("ĐƠN HÀNG TOÀN SÀN", "Tổng số đơn hàng", totalOrders, "Đơn hàng"));
        rows.add(List.of("ĐƠN HÀNG TOÀN SÀN", "Đơn hàng hoàn thành (COMPLETED)", completedOrders, "Tỷ lệ hoàn tất: " + percent(completedOrders, totalOrders) + "%"));
        rows.add(List.of("ĐƠN HÀNG TOÀN SÀN", "Đơn hàng đang xác nhận / xử lý", activeProcessingOrders, "Đơn hàng"));
        rows.add(List.of("ĐƠN HÀNG TOÀN SÀN", "Đơn hàng đang vận chuyển / đã giao", shippingOrders, "Đơn hàng"));
        rows.add(List.of("ĐƠN HÀNG TOÀN SÀN", "Đơn hàng đã hủy (CANCELLED)", cancelledOrders, "Tỷ lệ hủy: " + percent(cancelledOrders, totalOrders) + "%"));
        rows.add(List.of("ĐƠN HÀNG TOÀN SÀN", "Đơn hàng qua Kiểm định chất lượng", ordersWithInspection, "Tỷ lệ kiểm định: " + percent(ordersWithInspection, totalOrders) + "%"));

        rows.add(List.of("KIỂM ĐỊNH & TRUNG TÂM KIỂM ĐỊNH", "Tổng số hồ sơ kiểm định", inspections.size(), "Đơn kiểm định"));
        rows.add(List.of("KIỂM ĐỊNH & TRUNG TÂM KIỂM ĐỊNH", "Kiểm định tại Trung tâm (AT_CENTER)", atCenterCount, "Đơn"));
        rows.add(List.of("KIỂM ĐỊNH & TRUNG TÂM KIỂM ĐỊNH", "Kiểm định tại nhà (AT_HOME)", atHomeCount, "Đơn"));
        rows.add(List.of("KIỂM ĐỊNH & TRUNG TÂM KIỂM ĐỊNH", "Đạt kiểm định (PASSED / COMPLETED)", passedInspections, "Tỷ lệ đạt: " + percent(passedInspections, passedInspections + failedInspections) + "%"));
        rows.add(List.of("KIỂM ĐỊNH & TRUNG TÂM KIỂM ĐỊNH", "Không đạt kiểm định (FAILED)", failedInspections, "Đơn"));
        rows.add(List.of("KIỂM ĐỊNH & TRUNG TÂM KIỂM ĐỊNH", "Quỹ dự phòng cước hoàn đang giữ", heldReturnReserve, "VND"));

        rows.add(List.of("NGƯỜI DÙNG & eKYC", "Tổng số tài khoản người dùng", totalUsers, activeUsers + " tài khoản đang hoạt động"));
        rows.add(List.of("NGƯỜI DÙNG & eKYC", "Số lượng Người bán (SELLER)", totalSellers, "Tài khoản"));
        rows.add(List.of("NGƯỜI DÙNG & eKYC", "Hồ sơ eKYC đã duyệt / Tổng hồ sơ", ekycApproved + "/" + ekycTotal, "Tỷ lệ duyệt: " + percent(ekycApproved, ekycTotal) + "%"));
        rows.add(List.of("NGƯỜI DÙNG & eKYC", "Hồ sơ eKYC đang chờ thẩm định", ekycPending, "Hồ sơ"));

        rows.add(List.of("BÀI ĐĂNG & DANH MỤC", "Tổng số bài đăng chính thức trên sàn", officialPosts, "Không bao gồm bản nháp"));
        rows.add(List.of("BÀI ĐĂNG & DANH MỤC", "Bài đăng đang hiển thị (ACTIVE)", activePosts, "Tin đăng"));
        return rows;
    }

    private List<AdminOrderResponse> collectAdminOrders(
            OrderStatus status,
            EscrowStatus escrowStatus,
            Boolean hasInspection,
            String search,
            Instant from,
            Instant to
    ) {
        List<AdminOrderResponse> collected = new ArrayList<>();
        int pageIndex = 0;
        while (collected.size() < MAX_EXPORT_ROWS) {
            Page<AdminOrderResponse> page = adminOrderService.getAdminOrders(
                    status, escrowStatus, search, hasInspection, PageRequest.of(pageIndex, EXPORT_PAGE_SIZE));
            for (AdminOrderResponse item : page.getContent()) {
                if (withinRange(item.createdAt(), from, to)) {
                    collected.add(item);
                    if (collected.size() >= MAX_EXPORT_ROWS) {
                        break;
                    }
                }
            }
            if (page.isLast() || page.isEmpty()) {
                break;
            }
            pageIndex++;
        }
        return collected;
    }

    private List<SystemWalletTransactionResponse> collectWalletTransactions(
            SystemWalletTransactionType type,
            SystemWalletFundCategory fundCategory,
            Instant from,
            Instant to
    ) {
        List<SystemWalletTransactionResponse> collected = new ArrayList<>();
        int pageIndex = 0;
        while (collected.size() < MAX_EXPORT_ROWS) {
            Page<SystemWalletTransactionResponse> page = systemWalletService.getTransactions(
                    type, null, null, fundCategory, PageRequest.of(pageIndex, EXPORT_PAGE_SIZE));
            for (SystemWalletTransactionResponse item : page.getContent()) {
                if (withinRange(item.createdAt(), from, to)) {
                    collected.add(item);
                    if (collected.size() >= MAX_EXPORT_ROWS) {
                        break;
                    }
                }
            }
            if (page.isLast() || page.isEmpty()) {
                break;
            }
            pageIndex++;
        }
        return collected;
    }

    private List<WalletWithdrawal> collectWithdrawals(String status, Instant from, Instant to) {
        Instant effectiveFrom = from != null ? from : MIN_BOUND;
        Instant effectiveTo = to != null ? to : MAX_BOUND;
        return collectPages(pageable -> withdrawalRepository.findForExport(status, effectiveFrom, effectiveTo, pageable));
    }

    private List<InspectionOrder> collectInspections(String status, Instant from, Instant to) {
        Instant effectiveFrom = from != null ? from : MIN_BOUND;
        Instant effectiveTo = to != null ? to : MAX_BOUND;
        return collectPages(pageable -> inspectionOrderRepository.findForExport(status, effectiveFrom, effectiveTo, pageable));
    }

    private <T> List<T> collectPages(Function<PageRequest, Page<T>> loader) {
        List<T> collected = new ArrayList<>();
        int pageIndex = 0;
        while (collected.size() < MAX_EXPORT_ROWS) {
            Page<T> page = loader.apply(PageRequest.of(pageIndex, EXPORT_PAGE_SIZE));
            for (T item : page.getContent()) {
                collected.add(item);
                if (collected.size() >= MAX_EXPORT_ROWS) {
                    break;
                }
            }
            if (page.isLast() || page.isEmpty()) {
                break;
            }
            pageIndex++;
        }
        return collected;
    }

    private List<List<Object>> mapOrderRows(List<AdminOrderResponse> orders) {
        List<List<Object>> rows = new ArrayList<>(orders.size());
        for (AdminOrderResponse o : orders) {
            rows.add(rowOf(
                    text(o.id()),
                    text(o.postTitle()),
                    text(o.buyerName()),
                    text(o.buyerEmail()),
                    text(o.sellerName()),
                    text(o.sellerEmail()),
                    zeroIfNull(o.finalPrice()),
                    zeroIfNull(o.shippingFee()),
                    zeroIfNull(o.totalAmount()),
                    text(o.paymentMethod()),
                    text(o.status()),
                    text(o.escrowStatus()),
                    o.hasInspection() ? "Có" : "Không",
                    text(o.inspectionStatus()),
                    formatInstant(o.createdAt()),
                    formatInstant(o.paidAt()),
                    formatInstant(o.shippingDeliveredAt())
            ));
        }
        return rows;
    }

    private List<List<Object>> mapWithdrawalRows(List<WalletWithdrawal> withdrawals) {
        List<List<Object>> rows = new ArrayList<>(withdrawals.size());
        for (WalletWithdrawal w : withdrawals) {
            rows.add(rowOf(
                    text(w.getRequestCode()),
                    text(w.getId()),
                    resolveUserDisplayName(w.getUser()),
                    w.getUser() != null ? text(w.getUser().getEmail()) : "",
                    zeroIfNull(w.getAmount()),
                    text(w.getBankName()),
                    text(w.getBankCode()),
                    text(w.getAccountNumber()),
                    text(w.getAccountHolderName()),
                    text(w.getStatus()),
                    text(w.getBankTransactionRef()),
                    formatInstant(w.getCreatedAt()),
                    formatInstant(w.getTransferredAt()),
                    formatInstant(w.getCompletedAt()),
                    text(w.getAdminNote())
            ));
        }
        return rows;
    }

    private List<List<Object>> mapWalletTxRows(List<SystemWalletTransactionResponse> txs) {
        List<List<Object>> rows = new ArrayList<>(txs.size());
        for (SystemWalletTransactionResponse tx : txs) {
            rows.add(rowOf(
                    tx.id(),
                    text(tx.entryId()),
                    text(tx.type()),
                    text(tx.fundCategory()),
                    text(tx.deltaAction()),
                    zeroIfNull(tx.heldDelta()),
                    zeroIfNull(tx.shippingDelta()),
                    zeroIfNull(tx.revenueDelta()),
                    zeroIfNull(tx.totalDelta()),
                    zeroIfNull(tx.carrierFee()),
                    zeroIfNull(tx.unfundedExpense()),
                    zeroIfNull(tx.heldBalanceAfter()),
                    zeroIfNull(tx.shippingBalanceAfter()),
                    zeroIfNull(tx.revenueBalanceAfter()),
                    text(tx.orderId()),
                    text(tx.inspectionOrderId()),
                    text(tx.lalamoveOrderCode()),
                    text(tx.settlementReference()),
                    text(tx.settlementNote() != null ? tx.settlementNote() : tx.breakdownDescription()),
                    formatInstant(tx.createdAt())
            ));
        }
        return rows;
    }

    private List<List<Object>> mapInspectionRows(List<InspectionOrder> inspections) {
        List<List<Object>> rows = new ArrayList<>(inspections.size());
        for (InspectionOrder insp : inspections) {
            rows.add(rowOf(
                    text(insp.getId()),
                    insp.getOrder() != null ? text(insp.getOrder().getId()) : "",
                    insp.getPost() != null ? text(insp.getPost().getTitle()) : "",
                    resolveUserDisplayName(insp.getBuyer()),
                    resolveUserDisplayName(insp.getSeller()),
                    resolveUserDisplayName(insp.getInspector()),
                    resolveUserDisplayName(insp.getInspectionCenter()),
                    text(insp.getInspectionScope()),
                    text(insp.getOrderType()),
                    text(insp.getStatus()),
                    text(insp.getFeePayer()),
                    zeroIfNull(insp.getInspectionFee()),
                    zeroIfNull(insp.getShippingFee()),
                    zeroIfNull(insp.getTravelFee()),
                    zeroIfNull(insp.getReturnShippingReserveFee()),
                    zeroIfNull(insp.getBuyerFeeShare()),
                    zeroIfNull(insp.getSellerFeeShare()),
                    insp.getConditionScore(),
                    text(insp.getConditionGrade()),
                    formatInstant(insp.getCreatedAt()),
                    formatInstant(insp.getFeeSettledAt())
            ));
        }
        return rows;
    }

    private List<Object> rowOf(Object... values) {
        List<Object> row = new ArrayList<>(values.length);
        for (Object value : values) {
            row.add(value);
        }
        return row;
    }

    private String resolveUserDisplayName(User user) {
        if (user == null) {
            return "";
        }
        if (user.getProfile() != null && user.getProfile().getFullName() != null && !user.getProfile().getFullName().isBlank()) {
            return user.getProfile().getFullName();
        }
        return text(user.getEmail());
    }

    private void validateDateRange(Instant from, Instant to) {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new BadRequestException("Khoảng thời gian không hợp lệ: 'from' phải nhỏ hơn 'to'.");
        }
    }

    private boolean withinRange(Instant timestamp, Instant from, Instant to) {
        if (timestamp == null) {
            return from == null && to == null;
        }
        if (from != null && timestamp.isBefore(from)) {
            return false;
        }
        if (to != null && !timestamp.isBefore(to)) {
            return false;
        }
        return true;
    }

    private String formatInstant(Instant instant) {
        return instant == null ? "" : DATE_TIME_FMT.format(instant);
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String percent(long part, long total) {
        if (total <= 0) {
            return "0.0";
        }
        return BigDecimal.valueOf(part * 100.0 / total)
                .setScale(1, RoundingMode.HALF_UP)
                .toPlainString();
    }
}
