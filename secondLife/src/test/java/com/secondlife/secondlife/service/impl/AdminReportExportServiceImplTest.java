package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.response.AdminOrderResponse;
import com.secondlife.secondlife.dto.response.AdminOrderStatsResponse;
import com.secondlife.secondlife.dto.response.ReportExportPayload;
import com.secondlife.secondlife.dto.response.SystemWalletResponse;
import com.secondlife.secondlife.dto.response.SystemWalletTransactionResponse;
import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.entity.UserProfile;
import com.secondlife.secondlife.entity.WalletWithdrawal;
import com.secondlife.secondlife.enums.AccountStatus;
import com.secondlife.secondlife.enums.EscrowStatus;
import com.secondlife.secondlife.enums.InspectionOrderType;
import com.secondlife.secondlife.enums.OrderPaymentMethod;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.enums.ReportExportFormat;
import com.secondlife.secondlife.enums.SellerVerificationStatus;
import com.secondlife.secondlife.enums.SystemWalletDeltaAction;
import com.secondlife.secondlife.enums.SystemWalletFundCategory;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.SellerVerificationRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.repository.WalletWithdrawalRepository;
import com.secondlife.secondlife.service.AdminOrderService;
import com.secondlife.secondlife.service.SystemWalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminReportExportServiceImplTest {

    @Mock
    private AdminOrderService adminOrderService;
    @Mock
    private SystemWalletService systemWalletService;
    @Mock
    private WalletWithdrawalRepository withdrawalRepository;
    @Mock
    private InspectionOrderRepository inspectionOrderRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PostRepository postRepository;
    @Mock
    private SellerVerificationRepository sellerVerificationRepository;

    private AdminReportExportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AdminReportExportServiceImpl(
                adminOrderService,
                systemWalletService,
                withdrawalRepository,
                inspectionOrderRepository,
                userRepository,
                postRepository,
                sellerVerificationRepository
        );
    }

    @Test
    void exportOverviewReportProducesCsvAndMultiSheetXlsxFromDatabaseSources() throws Exception {
        Instant now = Instant.parse("2026-12-14T07:00:00Z");
        UUID orderId = UUID.randomUUID();
        UUID inspId = UUID.randomUUID();

        when(systemWalletService.getWallet()).thenReturn(new SystemWalletResponse(
                "MAIN", "VND",
                new BigDecimal("1200000"), new BigDecimal("80000"), new BigDecimal("350000"),
                new BigDecimal("1630000"), now,
                new BigDecimal("150000"), new BigDecimal("200000"),
                new BigDecimal("100000"), new BigDecimal("50000"),
                new BigDecimal("120000"), new BigDecimal("80000"),
                BigDecimal.ZERO, new BigDecimal("350000")
        ));
        when(adminOrderService.getAdminOrderStats()).thenReturn(AdminOrderStatsResponse.builder()
                .totalOrders(2)
                .confirmedOrders(0)
                .processingOrders(0)
                .shippingOrders(0)
                .deliveredOrders(0)
                .completedOrders(1)
                .cancelledOrders(0)
                .disputedOrders(0)
                .totalGmv(new BigDecimal("2500000"))
                .heldEscrowAmount(new BigDecimal("1000000"))
                .withInspectionCount(1)
                .build());

        AdminOrderResponse order = AdminOrderResponse.builder()
                .id(orderId)
                .postTitle("Tủ lạnh Inverter 180L")
                .buyerName("Người mua A")
                .buyerEmail("buyer@example.com")
                .sellerName("Người bán B")
                .sellerEmail("seller@example.com")
                .finalPrice(new BigDecimal("2500000"))
                .shippingFee(new BigDecimal("45000"))
                .totalAmount(new BigDecimal("2545000"))
                .paymentMethod(OrderPaymentMethod.WALLET)
                .status(OrderStatus.COMPLETED)
                .escrowStatus(EscrowStatus.RELEASED)
                .hasInspection(true)
                .inspectionStatus("PASSED")
                .createdAt(now)
                .build();
        when(adminOrderService.getAdminOrders(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(order)));

        SystemWalletTransactionResponse tx = new SystemWalletTransactionResponse(
                10L, orderId, SystemWalletTransactionType.SETTLEMENT,
                new BigDecimal("-2500000"), BigDecimal.ZERO, new BigDecimal("125000"),
                new BigDecimal("1200000"), new BigDecimal("80000"), new BigDecimal("350000"),
                now, null, BigDecimal.ZERO, BigDecimal.ZERO,
                "SWT-10", SystemWalletFundCategory.COMMISSION, new BigDecimal("125000"),
                SystemWalletDeltaAction.PLUS, BigDecimal.ZERO, null, "Quyết toán đơn",
                null, null, null, null, null, null, null, null, null,
                "REF-10", "Settlement note", null, null
        );
        when(systemWalletService.getTransactions(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(tx)));

        User requester = new User();
        requester.setEmail("seller@example.com");
        UserProfile profile = new UserProfile();
        profile.setFullName("Người bán B");
        requester.setProfile(profile);

        WalletWithdrawal withdrawal = new WalletWithdrawal(requester, new BigDecimal("500000"), "VCB", "0123456789", "NGUYEN VAN B");
        withdrawal.setId(UUID.randomUUID());
        withdrawal.setRequestCode("WD-001");
        withdrawal.setStatus("COMPLETED");
        when(withdrawalRepository.findForExport(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(withdrawal)));

        Post post = new Post();
        post.setTitle("Tủ lạnh Inverter 180L");
        InspectionOrder inspectionOrder = new InspectionOrder();
        inspectionOrder.setId(inspId);
        inspectionOrder.setPost(post);
        inspectionOrder.setOrderType(InspectionOrderType.AT_CENTER);
        inspectionOrder.setStatus("PASSED");
        inspectionOrder.setInspectionFee(new BigDecimal("150000"));
        inspectionOrder.setCreatedAt(now);
        when(inspectionOrderRepository.findForExport(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(inspectionOrder)));

        when(userRepository.count()).thenReturn(20L);
        when(userRepository.countByAccountStatus(AccountStatus.ACTIVE)).thenReturn(19L);
        when(userRepository.countByRoleCode("SELLER")).thenReturn(5L);
        when(sellerVerificationRepository.countByStatus(SellerVerificationStatus.APPROVED)).thenReturn(4L);
        when(sellerVerificationRepository.countByStatusIn(any())).thenReturn(1L);
        when(sellerVerificationRepository.count()).thenReturn(6L);
        when(postRepository.countByStatusNot("DRAFT")).thenReturn(25L);
        when(postRepository.countByStatus("ACTIVE")).thenReturn(18L);

        ReportExportPayload csvPayload = service.exportOverviewReport(
                ReportExportFormat.CSV, null, null, "Toàn thời gian");
        assertTrue(csvPayload.fileName().endsWith(".csv"));
        String csvText = new String(csvPayload.content(), 3, csvPayload.content().length - 3, StandardCharsets.UTF_8);
        assertTrue(csvText.contains("NHÓM CHỈ SỐ"));
        assertTrue(csvText.contains("2500000"));
        assertTrue(csvText.contains("Toàn thời gian"));

        ReportExportPayload xlsxPayload = service.exportOverviewReport(
                ReportExportFormat.XLSX, null, null, "Toàn thời gian");
        assertTrue(xlsxPayload.fileName().endsWith(".xlsx"));
        assertEquals(ReportExportFormat.XLSX.contentType(), xlsxPayload.contentType());

        Set<String> sheetFiles = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(xlsxPayload.content()))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().startsWith("xl/worksheets/")) {
                    sheetFiles.add(entry.getName());
                }
            }
        }
        assertEquals(5, sheetFiles.size());
    }

    @Test
    void exportOrdersAppliesDateFilterAndRejectsInvalidDateRange() {
        Instant from = Instant.parse("2026-12-10T00:00:00Z");
        Instant to = Instant.parse("2026-12-15T00:00:00Z");

        assertThrows(BadRequestException.class, () ->
                service.exportOrdersReport(ReportExportFormat.CSV, null, null, null, null, to, from));

        AdminOrderResponse inRange = AdminOrderResponse.builder()
                .id(UUID.randomUUID())
                .postTitle("Máy giặt")
                .finalPrice(new BigDecimal("3000000"))
                .shippingFee(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("3000000"))
                .status(OrderStatus.CONFIRMED)
                .escrowStatus(EscrowStatus.HELD)
                .createdAt(Instant.parse("2026-12-12T10:00:00Z"))
                .build();
        AdminOrderResponse outOfRange = AdminOrderResponse.builder()
                .id(UUID.randomUUID())
                .postTitle("Tủ cũ quá hạn")
                .finalPrice(new BigDecimal("1000000"))
                .shippingFee(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("1000000"))
                .status(OrderStatus.CONFIRMED)
                .escrowStatus(EscrowStatus.HELD)
                .createdAt(Instant.parse("2026-12-01T10:00:00Z"))
                .build();

        when(adminOrderService.getAdminOrders(eq(OrderStatus.CONFIRMED), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(inRange, outOfRange)));

        ReportExportPayload payload = service.exportOrdersReport(
                ReportExportFormat.CSV, OrderStatus.CONFIRMED, null, null, null, from, to);
        String csvText = new String(payload.content(), StandardCharsets.UTF_8);
        assertTrue(csvText.contains("Máy giặt"));
        assertTrue(!csvText.contains("Tủ cũ quá hạn"));
    }
}
