package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.response.OrderCommissionItemResponse;
import com.secondlife.secondlife.dto.response.OtherRevenueItemResponse;
import com.secondlife.secondlife.dto.response.RevenueCommissionSummaryResponse;
import com.secondlife.secondlife.entity.Category;
import com.secondlife.secondlife.entity.CreditPurchase;
import com.secondlife.secondlife.entity.Order;
import com.secondlife.secondlife.entity.OrderCommissionSnapshot;
import com.secondlife.secondlife.entity.OrderSettlement;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.SystemWalletTransaction;
import com.secondlife.secondlife.entity.TopupPackagePurchase;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.CommissionRuleType;
import com.secondlife.secondlife.enums.CreditPurchaseStatus;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;
import com.secondlife.secondlife.repository.CategoryRepository;
import com.secondlife.secondlife.repository.CreditPurchaseRepository;
import com.secondlife.secondlife.repository.OrderCommissionSnapshotRepository;
import com.secondlife.secondlife.repository.OrderRepository;
import com.secondlife.secondlife.repository.OrderSettlementRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.SystemWalletTransactionRepository;
import com.secondlife.secondlife.repository.TopupPackagePurchaseRepository;
import com.secondlife.secondlife.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminRevenueCommissionServiceImplTest {

    @Mock
    private OrderSettlementRepository orderSettlementRepository;
    @Mock
    private OrderCommissionSnapshotRepository commissionSnapshotRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private PostRepository postRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private SystemWalletTransactionRepository systemWalletTransactionRepository;
    @Mock
    private TopupPackagePurchaseRepository topupPackagePurchaseRepository;
    @Mock
    private CreditPurchaseRepository creditPurchaseRepository;

    private AdminRevenueCommissionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AdminRevenueCommissionServiceImpl(
                orderSettlementRepository,
                commissionSnapshotRepository,
                orderRepository,
                postRepository,
                categoryRepository,
                userRepository,
                systemWalletTransactionRepository,
                topupPackagePurchaseRepository,
                creditPurchaseRepository
        );
    }

    @Test
    void getRevenueCommissionSummary_aggregatesAllRevenueStreamsAndBreakdowns() {
        UUID orderId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID snapshotId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();

        Post post = new Post();
        post.setId(postId);
        post.setTitle("iPhone 15 Pro");
        post.setCategoryId(categoryId);

        Order order = new Order();
        order.setId(orderId);
        order.setPost(post);
        order.setFinalPrice(new BigDecimal("20000000.00"));

        Category category = new Category();
        category.setId(categoryId);
        category.setName("Điện thoại");

        User seller = new User();
        seller.setId(sellerId);
        seller.setEmail("seller@secondlife.vn");

        OrderCommissionSnapshot snapshot = new OrderCommissionSnapshot();
        snapshot.setId(snapshotId);
        snapshot.setOrderId(orderId);
        snapshot.setRuleId(UUID.randomUUID());
        snapshot.setRuleName("Hoa hồng Điện thoại 5%");
        snapshot.setRuleType(CommissionRuleType.CATEGORY);
        snapshot.setCategoryId(categoryId);
        snapshot.setRate(new BigDecimal("0.050000"));

        OrderSettlement settlement = new OrderSettlement();
        settlement.setId(UUID.randomUUID());
        settlement.setOrderId(orderId);
        settlement.setCommissionSnapshotId(snapshotId);
        settlement.setBuyerId(buyerId);
        settlement.setSellerId(sellerId);
        settlement.setCommissionBase(new BigDecimal("20000000.00"));
        settlement.setRawCommission(new BigDecimal("1000000.00"));
        settlement.setPlatformCommission(new BigDecimal("1000000.00"));
        settlement.setSellerPayout(new BigDecimal("19000000.00"));
        settlement.setShippingFee(new BigDecimal("40000.00"));
        settlement.setCurrency("VND");
        settlement.setSettledAt(Instant.parse("2026-11-28T05:00:00Z"));

        SystemWalletTransaction inspTx = new SystemWalletTransaction();
        inspTx.setType(SystemWalletTransactionType.INSPECTION_SETTLEMENT);
        inspTx.setRevenueDelta(new BigDecimal("150000.00"));
        inspTx.setCreatedAt(Instant.parse("2026-11-28T06:00:00Z"));

        TopupPackagePurchase pkg = new TopupPackagePurchase();
        pkg.setId(UUID.randomUUID());
        pkg.setUserId(sellerId);
        pkg.setPackageName("Gói Pro");
        pkg.setPrice(new BigDecimal("299000.00"));
        pkg.setCurrency("VND");
        pkg.setCreatedAt(Instant.parse("2026-11-28T07:00:00Z"));

        CreditPurchase credit = new CreditPurchase();
        credit.setId(UUID.randomUUID());
        credit.setUserId(sellerId);
        credit.setFinalFee(new BigDecimal("50000.00"));
        credit.setCurrency("VND");
        credit.setStatus(CreditPurchaseStatus.PAID);
        credit.setPaidAt(Instant.parse("2026-11-28T08:00:00Z"));
        credit.setCreatedAt(Instant.parse("2026-11-28T08:00:00Z"));

        when(orderSettlementRepository.findAllInRange(any(), any())).thenReturn(List.of(settlement));
        when(systemWalletTransactionRepository.findRevenueEventsByTypeInRange(
                eq(SystemWalletTransactionType.INSPECTION_SETTLEMENT), any(), any())).thenReturn(List.of(inspTx));
        when(topupPackagePurchaseRepository.findAllInRange(any(), any())).thenReturn(List.of(pkg));
        when(creditPurchaseRepository.findAllByStatusInRange(eq(CreditPurchaseStatus.PAID), any(), any()))
                .thenReturn(List.of(credit));

        when(orderRepository.findAllById(any())).thenReturn(List.of(order));
        when(postRepository.findAllById(any())).thenReturn(List.of(post));
        when(commissionSnapshotRepository.findByIdIn(any())).thenReturn(List.of(snapshot));
        when(categoryRepository.findAllById(any())).thenReturn(List.of(category));
        when(userRepository.findAllById(any())).thenReturn(List.of(seller));

        RevenueCommissionSummaryResponse summary = service.getRevenueCommissionSummary(null, null);

        assertEquals(new BigDecimal("1000000.00"), summary.totalOrderCommission());
        assertEquals(new BigDecimal("150000.00"), summary.totalInspectionRetainedFee());
        assertEquals(new BigDecimal("299000.00"), summary.totalPackageRevenue());
        assertEquals(new BigDecimal("50000.00"), summary.totalCreditPurchaseRevenue());
        assertEquals(new BigDecimal("1499000.00"), summary.totalPlatformRevenue());
        assertEquals(1L, summary.settledOrderCount());
        assertEquals(1, summary.dailyTrend().size());
        assertEquals(1, summary.categoryBreakdown().size());
        assertEquals("Điện thoại", summary.categoryBreakdown().get(0).categoryName());
        assertEquals(1, summary.topSellers().size());
    }

    @Test
    void getOrderCommissionItems_mapsBatchFetchedDataWithoutNPlusOne() {
        UUID orderId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        UUID snapshotId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();

        Post post = new Post();
        post.setId(postId);
        post.setTitle("MacBook Air M2");

        Order order = new Order();
        order.setId(orderId);
        order.setPost(post);
        order.setFinalPrice(new BigDecimal("18000000.00"));

        OrderCommissionSnapshot snapshot = new OrderCommissionSnapshot();
        snapshot.setId(snapshotId);
        snapshot.setRuleId(UUID.randomUUID());
        snapshot.setRuleName("Default 5%");
        snapshot.setRuleType(CommissionRuleType.DEFAULT);
        snapshot.setRate(new BigDecimal("0.050000"));

        OrderSettlement settlement = new OrderSettlement();
        settlement.setId(UUID.randomUUID());
        settlement.setOrderId(orderId);
        settlement.setCommissionSnapshotId(snapshotId);
        settlement.setBuyerId(buyerId);
        settlement.setSellerId(sellerId);
        settlement.setCommissionBase(new BigDecimal("18000000.00"));
        settlement.setRawCommission(new BigDecimal("900000.00"));
        settlement.setPlatformCommission(new BigDecimal("900000.00"));
        settlement.setSellerPayout(new BigDecimal("17100000.00"));
        settlement.setShippingFee(new BigDecimal("30000.00"));
        settlement.setCurrency("VND");
        settlement.setSettledAt(Instant.now());

        PageRequest pageable = PageRequest.of(0, 10);
        when(orderSettlementRepository.searchSettledOrders(any(), any(), any(), any(), any(), any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(settlement), pageable, 1));
        when(orderRepository.findAllById(any())).thenReturn(List.of(order));
        when(postRepository.findAllById(any())).thenReturn(List.of(post));
        when(commissionSnapshotRepository.findByIdIn(any())).thenReturn(List.of(snapshot));
        when(userRepository.findAllById(any())).thenReturn(List.of());

        Page<OrderCommissionItemResponse> page = service.getOrderCommissionItems(null, null, null, null, null, null, pageable);

        assertEquals(1, page.getTotalElements());
        assertEquals("MacBook Air M2", page.getContent().get(0).postTitle());
        assertEquals(new BigDecimal("900000.00"), page.getContent().get(0).platformCommission());
    }

    @Test
    void getOtherRevenueItems_combinesPackageAndCreditWhenTypeNotSpecified() {
        UUID userId = UUID.randomUUID();
        TopupPackagePurchase pkg = new TopupPackagePurchase();
        pkg.setId(UUID.randomUUID());
        pkg.setUserId(userId);
        pkg.setPackageName("Gói Cơ Bản");
        pkg.setPrice(new BigDecimal("100000.00"));
        pkg.setCurrency("VND");
        pkg.setCreatedAt(Instant.parse("2026-11-29T10:00:00Z"));

        CreditPurchase credit = new CreditPurchase();
        credit.setId(UUID.randomUUID());
        credit.setUserId(userId);
        credit.setFinalFee(new BigDecimal("20000.00"));
        credit.setCurrency("VND");
        credit.setStatus(CreditPurchaseStatus.PAID);
        credit.setPaidAt(Instant.parse("2026-11-30T10:00:00Z"));
        credit.setCreatedAt(Instant.parse("2026-11-30T10:00:00Z"));

        when(topupPackagePurchaseRepository.findAllInRange(any(), any())).thenReturn(List.of(pkg));
        when(creditPurchaseRepository.findAllByStatusInRange(eq(CreditPurchaseStatus.PAID), any(), any()))
                .thenReturn(List.of(credit));
        when(userRepository.findAllById(any())).thenReturn(List.of());

        Page<OtherRevenueItemResponse> page = service.getOtherRevenueItems(null, null, null, PageRequest.of(0, 10));

        assertEquals(2, page.getTotalElements());
        assertEquals("CREDIT", page.getContent().get(0).revenueType());
        assertEquals("PACKAGE", page.getContent().get(1).revenueType());
    }
}
