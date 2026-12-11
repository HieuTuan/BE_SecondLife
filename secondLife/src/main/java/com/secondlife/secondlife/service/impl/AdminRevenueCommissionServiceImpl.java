package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.common.FinanceFormatUtils;
import com.secondlife.secondlife.dto.response.CategoryCommissionBreakdownResponse;
import com.secondlife.secondlife.dto.response.DailyRevenuePointResponse;
import com.secondlife.secondlife.dto.response.OrderCommissionItemResponse;
import com.secondlife.secondlife.dto.response.OtherRevenueItemResponse;
import com.secondlife.secondlife.dto.response.RevenueCommissionSummaryResponse;
import com.secondlife.secondlife.dto.response.SellerCommissionBreakdownResponse;
import com.secondlife.secondlife.entity.Category;
import com.secondlife.secondlife.entity.CreditPurchase;
import com.secondlife.secondlife.entity.Order;
import com.secondlife.secondlife.entity.OrderCommissionSnapshot;
import com.secondlife.secondlife.entity.OrderSettlement;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.SystemWalletTransaction;
import com.secondlife.secondlife.entity.TopupPackagePurchase;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.CreditPurchaseStatus;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.repository.CategoryRepository;
import com.secondlife.secondlife.repository.CreditPurchaseRepository;
import com.secondlife.secondlife.repository.OrderCommissionSnapshotRepository;
import com.secondlife.secondlife.repository.OrderRepository;
import com.secondlife.secondlife.repository.OrderSettlementRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.SystemWalletTransactionRepository;
import com.secondlife.secondlife.repository.TopupPackagePurchaseRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.AdminRevenueCommissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminRevenueCommissionServiceImpl implements AdminRevenueCommissionService {

    private static final BigDecimal ZERO = FinanceFormatUtils.ZERO;
    private static final Instant MAX_INSTANT = Instant.parse("9999-12-31T23:59:59Z");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE.withZone(VN_ZONE);

    private final OrderSettlementRepository orderSettlementRepository;
    private final OrderCommissionSnapshotRepository commissionSnapshotRepository;
    private final OrderRepository orderRepository;
    private final PostRepository postRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final SystemWalletTransactionRepository systemWalletTransactionRepository;
    private final TopupPackagePurchaseRepository topupPackagePurchaseRepository;
    private final CreditPurchaseRepository creditPurchaseRepository;

    @Override
    @Transactional(readOnly = true)
    public RevenueCommissionSummaryResponse getRevenueCommissionSummary(Instant from, Instant to) {
        Instant effectiveFrom = from != null ? from : Instant.EPOCH;
        Instant effectiveTo = to != null ? to : MAX_INSTANT;
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BadRequestException("Thời gian bắt đầu không được sau thời gian kết thúc");
        }

        List<OrderSettlement> settlements = orderSettlementRepository.findAllInRange(effectiveFrom, effectiveTo);
        List<SystemWalletTransaction> inspectionRevenues = systemWalletTransactionRepository
                .findRevenueEventsByTypeInRange(SystemWalletTransactionType.INSPECTION_SETTLEMENT, effectiveFrom, effectiveTo);
        List<TopupPackagePurchase> packagePurchases = topupPackagePurchaseRepository.findAllInRange(effectiveFrom, effectiveTo);
        List<CreditPurchase> creditPurchases = creditPurchaseRepository
                .findAllByStatusInRange(CreditPurchaseStatus.PAID, effectiveFrom, effectiveTo);

        SettlementLookup lookup = loadSettlementLookup(settlements);

        BigDecimal totalOrderCommission = ZERO;
        BigDecimal totalSettledGmv = ZERO;
        Map<String, DailyAccumulator> dailyMap = new TreeMap<>();
        Map<UUID, CategoryAccumulator> categoryMap = new HashMap<>();
        Map<UUID, SellerAccumulator> sellerMap = new HashMap<>();

        for (OrderSettlement settlement : settlements) {
            BigDecimal commission = FinanceFormatUtils.scaleMoney(settlement.getPlatformCommission());
            BigDecimal base = FinanceFormatUtils.scaleMoney(settlement.getCommissionBase());
            BigDecimal sellerPayout = FinanceFormatUtils.scaleMoney(settlement.getSellerPayout());
            totalOrderCommission = FinanceFormatUtils.scaleMoney(totalOrderCommission.add(commission));
            totalSettledGmv = FinanceFormatUtils.scaleMoney(totalSettledGmv.add(base));

            String dayKey = DAY_FORMAT.format(settlement.getSettledAt());
            DailyAccumulator dayAcc = dailyMap.computeIfAbsent(dayKey, k -> new DailyAccumulator());
            dayAcc.orderCommission = FinanceFormatUtils.scaleMoney(dayAcc.orderCommission.add(commission));
            dayAcc.settledOrderCount++;

            UUID categoryId = resolveCategoryId(settlement, lookup);
            String categoryName = categoryId == null
                    ? "Chưa phân loại"
                    : lookup.categoryNames().getOrDefault(categoryId, "Chưa phân loại");
            CategoryAccumulator catAcc = categoryMap.computeIfAbsent(
                    categoryId, k -> new CategoryAccumulator(categoryId, categoryName));
            catAcc.orderCount++;
            catAcc.totalGmv = FinanceFormatUtils.scaleMoney(catAcc.totalGmv.add(base));
            catAcc.totalCommission = FinanceFormatUtils.scaleMoney(catAcc.totalCommission.add(commission));

            UUID sellerId = settlement.getSellerId();
            User seller = lookup.users().get(sellerId);
            SellerAccumulator sellerAcc = sellerMap.computeIfAbsent(
                    sellerId, k -> new SellerAccumulator(sellerId, resolveDisplayName(seller), seller != null ? seller.getEmail() : null));
            sellerAcc.orderCount++;
            sellerAcc.totalGmv = FinanceFormatUtils.scaleMoney(sellerAcc.totalGmv.add(base));
            sellerAcc.totalCommission = FinanceFormatUtils.scaleMoney(sellerAcc.totalCommission.add(commission));
            sellerAcc.totalSellerPayout = FinanceFormatUtils.scaleMoney(sellerAcc.totalSellerPayout.add(sellerPayout));
        }

        BigDecimal totalInspectionRetainedFee = ZERO;
        for (SystemWalletTransaction tx : inspectionRevenues) {
            BigDecimal rev = FinanceFormatUtils.scaleMoney(tx.getRevenueDelta());
            totalInspectionRetainedFee = FinanceFormatUtils.scaleMoney(totalInspectionRetainedFee.add(rev));
            String dayKey = DAY_FORMAT.format(tx.getCreatedAt());
            DailyAccumulator dayAcc = dailyMap.computeIfAbsent(dayKey, k -> new DailyAccumulator());
            dayAcc.inspectionRetainedFee = FinanceFormatUtils.scaleMoney(dayAcc.inspectionRetainedFee.add(rev));
        }

        BigDecimal totalPackageRevenue = ZERO;
        for (TopupPackagePurchase purchase : packagePurchases) {
            BigDecimal price = FinanceFormatUtils.scaleMoney(purchase.getPrice());
            totalPackageRevenue = FinanceFormatUtils.scaleMoney(totalPackageRevenue.add(price));
            String dayKey = DAY_FORMAT.format(purchase.getCreatedAt());
            DailyAccumulator dayAcc = dailyMap.computeIfAbsent(dayKey, k -> new DailyAccumulator());
            dayAcc.packageRevenue = FinanceFormatUtils.scaleMoney(dayAcc.packageRevenue.add(price));
        }

        BigDecimal totalCreditPurchaseRevenue = ZERO;
        for (CreditPurchase purchase : creditPurchases) {
            BigDecimal fee = FinanceFormatUtils.scaleMoney(purchase.getFinalFee());
            totalCreditPurchaseRevenue = FinanceFormatUtils.scaleMoney(totalCreditPurchaseRevenue.add(fee));
            Instant ts = purchase.getPaidAt() != null ? purchase.getPaidAt() : purchase.getCreatedAt();
            String dayKey = DAY_FORMAT.format(ts);
            DailyAccumulator dayAcc = dailyMap.computeIfAbsent(dayKey, k -> new DailyAccumulator());
            dayAcc.creditPurchaseRevenue = FinanceFormatUtils.scaleMoney(dayAcc.creditPurchaseRevenue.add(fee));
        }

        BigDecimal totalPlatformRevenue = FinanceFormatUtils.scaleMoney(
                totalOrderCommission
                        .add(totalInspectionRetainedFee)
                        .add(totalPackageRevenue)
                        .add(totalCreditPurchaseRevenue)
        );

        BigDecimal averageCommissionRate = totalSettledGmv.signum() > 0
                ? totalOrderCommission.divide(totalSettledGmv, 6, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);

        List<DailyRevenuePointResponse> dailyTrend = dailyMap.entrySet().stream()
                .map(entry -> {
                    DailyAccumulator acc = entry.getValue();
                    BigDecimal dayTotal = FinanceFormatUtils.scaleMoney(
                            acc.orderCommission
                                    .add(acc.inspectionRetainedFee)
                                    .add(acc.packageRevenue)
                                    .add(acc.creditPurchaseRevenue)
                    );
                    return new DailyRevenuePointResponse(
                            entry.getKey(),
                            acc.orderCommission,
                            acc.inspectionRetainedFee,
                            acc.packageRevenue,
                            acc.creditPurchaseRevenue,
                            dayTotal,
                            acc.settledOrderCount
                    );
                })
                .toList();

        List<CategoryCommissionBreakdownResponse> categoryBreakdown = categoryMap.values().stream()
                .sorted(Comparator.comparing((CategoryAccumulator c) -> c.totalCommission).reversed())
                .map(cat -> new CategoryCommissionBreakdownResponse(
                        cat.categoryId,
                        cat.categoryName,
                        cat.orderCount,
                        cat.totalGmv,
                        cat.totalCommission,
                        cat.totalGmv.signum() > 0
                                ? cat.totalCommission.divide(cat.totalGmv, 6, RoundingMode.HALF_UP)
                                : BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP)
                ))
                .toList();

        List<SellerCommissionBreakdownResponse> topSellers = sellerMap.values().stream()
                .sorted(Comparator.comparing((SellerAccumulator s) -> s.totalCommission).reversed())
                .limit(10)
                .map(s -> new SellerCommissionBreakdownResponse(
                        s.sellerId,
                        s.sellerName,
                        s.sellerEmail,
                        s.orderCount,
                        s.totalGmv,
                        s.totalCommission,
                        s.totalSellerPayout
                ))
                .toList();

        return new RevenueCommissionSummaryResponse(
                totalOrderCommission,
                totalInspectionRetainedFee,
                totalPackageRevenue,
                totalCreditPurchaseRevenue,
                totalPlatformRevenue,
                totalSettledGmv,
                settlements.size(),
                averageCommissionRate,
                dailyTrend,
                categoryBreakdown,
                topSellers
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OrderCommissionItemResponse> getOrderCommissionItems(Instant from,
                                                                     Instant to,
                                                                     UUID categoryId,
                                                                     UUID sellerId,
                                                                     UUID ruleId,
                                                                     String q,
                                                                     Pageable pageable) {
        Instant effectiveFrom = from != null ? from : Instant.EPOCH;
        Instant effectiveTo = to != null ? to : MAX_INSTANT;
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BadRequestException("Thời gian bắt đầu không được sau thời gian kết thúc");
        }

        Page<OrderSettlement> page = orderSettlementRepository.searchSettledOrders(
                effectiveFrom, effectiveTo, categoryId, sellerId, ruleId, FinanceFormatUtils.trimToNull(q), pageable);
        if (page.isEmpty()) {
            return Page.empty(pageable);
        }

        SettlementLookup lookup = loadSettlementLookup(page.getContent());
        return page.map(settlement -> {
            Order order = lookup.orders().get(settlement.getOrderId());
            Post post = order != null && order.getPost() != null ? lookup.posts().get(order.getPost().getId()) : null;
            OrderCommissionSnapshot snapshot = lookup.snapshots().get(settlement.getCommissionSnapshotId());
            UUID resolvedCategoryId = resolveCategoryId(settlement, lookup);
            String categoryName = resolvedCategoryId == null
                    ? "Chưa phân loại"
                    : lookup.categoryNames().getOrDefault(resolvedCategoryId, "Chưa phân loại");
            User buyer = lookup.users().get(settlement.getBuyerId());
            User seller = lookup.users().get(settlement.getSellerId());

            return new OrderCommissionItemResponse(
                    settlement.getId(),
                    settlement.getOrderId(),
                    post != null ? post.getId() : null,
                    post != null ? post.getTitle() : null,
                    resolvedCategoryId,
                    categoryName,
                    settlement.getBuyerId(),
                    resolveDisplayName(buyer),
                    settlement.getSellerId(),
                    resolveDisplayName(seller),
                    order != null ? FinanceFormatUtils.scaleMoney(order.getFinalPrice()) : FinanceFormatUtils.scaleMoney(settlement.getCommissionBase()),
                    FinanceFormatUtils.scaleMoney(settlement.getCommissionBase()),
                    snapshot != null ? snapshot.getRate() : null,
                    FinanceFormatUtils.scaleMoney(settlement.getRawCommission()),
                    FinanceFormatUtils.scaleMoney(settlement.getPlatformCommission()),
                    FinanceFormatUtils.scaleMoney(settlement.getSellerPayout()),
                    FinanceFormatUtils.scaleMoney(settlement.getShippingFee()),
                    snapshot != null ? snapshot.getRuleId() : null,
                    snapshot != null ? snapshot.getRuleName() : null,
                    snapshot != null && snapshot.getRuleType() != null ? snapshot.getRuleType().name() : null,
                    settlement.getCurrency(),
                    settlement.getSettledAt()
            );
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OtherRevenueItemResponse> getOtherRevenueItems(String revenueType,
                                                               Instant from,
                                                               Instant to,
                                                               Pageable pageable) {
        Instant effectiveFrom = from != null ? from : Instant.EPOCH;
        Instant effectiveTo = to != null ? to : MAX_INSTANT;
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BadRequestException("Thời gian bắt đầu không được sau thời gian kết thúc");
        }

        String normalizedType = FinanceFormatUtils.trimToNull(revenueType);
        if ("PACKAGE".equalsIgnoreCase(normalizedType)) {
            Page<TopupPackagePurchase> page = topupPackagePurchaseRepository
                    .findPageInRange(effectiveFrom, effectiveTo, pageable);
            if (page.isEmpty()) {
                return Page.empty(pageable);
            }
            Set<UUID> userIds = new HashSet<>();
            for (TopupPackagePurchase p : page.getContent()) {
                userIds.add(p.getUserId());
            }
            Map<UUID, User> users = loadUsersById(userIds);
            return page.map(p -> toPackageRevenueItem(p, users.get(p.getUserId())));
        }

        if ("CREDIT".equalsIgnoreCase(normalizedType)) {
            Page<CreditPurchase> page = creditPurchaseRepository
                    .findPageByStatusInRange(CreditPurchaseStatus.PAID, effectiveFrom, effectiveTo, pageable);
            if (page.isEmpty()) {
                return Page.empty(pageable);
            }
            Set<UUID> userIds = new HashSet<>();
            for (CreditPurchase c : page.getContent()) {
                userIds.add(c.getUserId());
            }
            Map<UUID, User> users = loadUsersById(userIds);
            return page.map(c -> toCreditRevenueItem(c, users.get(c.getUserId())));
        }

        List<TopupPackagePurchase> packages = topupPackagePurchaseRepository.findAllInRange(effectiveFrom, effectiveTo);
        List<CreditPurchase> credits = creditPurchaseRepository
                .findAllByStatusInRange(CreditPurchaseStatus.PAID, effectiveFrom, effectiveTo);

        Set<UUID> userIds = new HashSet<>();
        for (TopupPackagePurchase p : packages) userIds.add(p.getUserId());
        for (CreditPurchase c : credits) userIds.add(c.getUserId());
        Map<UUID, User> users = loadUsersById(userIds);

        List<OtherRevenueItemResponse> combined = new ArrayList<>(packages.size() + credits.size());
        for (TopupPackagePurchase p : packages) {
            combined.add(toPackageRevenueItem(p, users.get(p.getUserId())));
        }
        for (CreditPurchase c : credits) {
            combined.add(toCreditRevenueItem(c, users.get(c.getUserId())));
        }
        combined.sort(Comparator.comparing(
                OtherRevenueItemResponse::occurredAt,
                Comparator.nullsLast(Comparator.reverseOrder())
        ));

        int total = combined.size();
        int start = (int) pageable.getOffset();
        if (start >= total) {
            return new PageImpl<>(List.of(), pageable, total);
        }
        int end = Math.min(start + pageable.getPageSize(), total);
        return new PageImpl<>(combined.subList(start, end), pageable, total);
    }

    private SettlementLookup loadSettlementLookup(List<OrderSettlement> settlements) {
        if (settlements == null || settlements.isEmpty()) {
            return SettlementLookup.EMPTY;
        }
        Set<UUID> orderIds = new HashSet<>();
        Set<UUID> snapshotIds = new HashSet<>();
        Set<UUID> userIds = new HashSet<>();
        for (OrderSettlement s : settlements) {
            if (s.getOrderId() != null) orderIds.add(s.getOrderId());
            if (s.getCommissionSnapshotId() != null) snapshotIds.add(s.getCommissionSnapshotId());
            if (s.getBuyerId() != null) userIds.add(s.getBuyerId());
            if (s.getSellerId() != null) userIds.add(s.getSellerId());
        }

        Map<UUID, Order> orders = new HashMap<>();
        Set<UUID> postIds = new HashSet<>();
        if (!orderIds.isEmpty()) {
            for (Order order : orderRepository.findAllById(orderIds)) {
                orders.put(order.getId(), order);
                if (order.getPost() != null && order.getPost().getId() != null) {
                    postIds.add(order.getPost().getId());
                }
            }
        }

        Map<UUID, Post> posts = new HashMap<>();
        Set<UUID> categoryIds = new HashSet<>();
        if (!postIds.isEmpty()) {
            for (Post post : postRepository.findAllById(postIds)) {
                posts.put(post.getId(), post);
                if (post.getCategoryId() != null) {
                    categoryIds.add(post.getCategoryId());
                }
            }
        }

        Map<UUID, OrderCommissionSnapshot> snapshots = new HashMap<>();
        if (!snapshotIds.isEmpty()) {
            for (OrderCommissionSnapshot snapshot : commissionSnapshotRepository.findByIdIn(snapshotIds)) {
                snapshots.put(snapshot.getId(), snapshot);
                if (snapshot.getCategoryId() != null) {
                    categoryIds.add(snapshot.getCategoryId());
                }
            }
        }

        Map<UUID, String> categoryNames = new HashMap<>();
        if (!categoryIds.isEmpty()) {
            for (Category category : categoryRepository.findAllById(categoryIds)) {
                categoryNames.put(category.getId(), category.getName());
            }
        }

        Map<UUID, User> users = loadUsersById(userIds);
        return new SettlementLookup(orders, posts, snapshots, categoryNames, users);
    }

    private UUID resolveCategoryId(OrderSettlement settlement, SettlementLookup lookup) {
        Order order = lookup.orders().get(settlement.getOrderId());
        if (order != null && order.getPost() != null) {
            Post post = lookup.posts().get(order.getPost().getId());
            if (post != null && post.getCategoryId() != null) {
                return post.getCategoryId();
            }
        }
        OrderCommissionSnapshot snapshot = lookup.snapshots().get(settlement.getCommissionSnapshotId());
        return snapshot != null ? snapshot.getCategoryId() : null;
    }

    private Map<UUID, User> loadUsersById(Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, User> result = new HashMap<>();
        for (User user : userRepository.findAllById(userIds)) {
            if (user != null && user.getId() != null) {
                result.put(user.getId(), user);
            }
        }
        return result;
    }

    private OtherRevenueItemResponse toPackageRevenueItem(TopupPackagePurchase purchase, User user) {
        return new OtherRevenueItemResponse(
                purchase.getId(),
                "PACKAGE",
                purchase.getPackageName(),
                String.format("Đăng tin: %d | AI Chat: %d | Định giá: %d",
                        purchase.getPostCredits(), purchase.getChatCredits(), purchase.getValuationCredits()),
                purchase.getUserId(),
                resolveDisplayName(user),
                FinanceFormatUtils.scaleMoney(purchase.getPrice()),
                purchase.getCurrency(),
                "PAID",
                purchase.getCreatedAt()
        );
    }

    private OtherRevenueItemResponse toCreditRevenueItem(CreditPurchase purchase, User user) {
        return new OtherRevenueItemResponse(
                purchase.getId(),
                "CREDIT",
                "Mua lượt sử dụng lẻ",
                String.format("Đăng tin: %d | AI Chat: %d | Định giá: %d",
                        purchase.getListingQuantity(), purchase.getAiChatQuantity(), purchase.getValuationQuantity()),
                purchase.getUserId(),
                resolveDisplayName(user),
                FinanceFormatUtils.scaleMoney(purchase.getFinalFee()),
                purchase.getCurrency(),
                purchase.getStatus().name(),
                purchase.getPaidAt() != null ? purchase.getPaidAt() : purchase.getCreatedAt()
        );
    }

    private static String resolveDisplayName(User user) {
        if (user == null) {
            return null;
        }
        if (user.getProfile() != null && user.getProfile().getFullName() != null
                && !user.getProfile().getFullName().isBlank()) {
            return user.getProfile().getFullName().trim();
        }
        return user.getEmail();
    }

    private static class DailyAccumulator {
        BigDecimal orderCommission = ZERO;
        BigDecimal inspectionRetainedFee = ZERO;
        BigDecimal packageRevenue = ZERO;
        BigDecimal creditPurchaseRevenue = ZERO;
        long settledOrderCount = 0L;
    }

    private static class CategoryAccumulator {
        final UUID categoryId;
        final String categoryName;
        long orderCount = 0L;
        BigDecimal totalGmv = ZERO;
        BigDecimal totalCommission = ZERO;

        CategoryAccumulator(UUID categoryId, String categoryName) {
            this.categoryId = categoryId;
            this.categoryName = categoryName;
        }
    }

    private static class SellerAccumulator {
        final UUID sellerId;
        final String sellerName;
        final String sellerEmail;
        long orderCount = 0L;
        BigDecimal totalGmv = ZERO;
        BigDecimal totalCommission = ZERO;
        BigDecimal totalSellerPayout = ZERO;

        SellerAccumulator(UUID sellerId, String sellerName, String sellerEmail) {
            this.sellerId = sellerId;
            this.sellerName = sellerName;
            this.sellerEmail = sellerEmail;
        }
    }

    private record SettlementLookup(
            Map<UUID, Order> orders,
            Map<UUID, Post> posts,
            Map<UUID, OrderCommissionSnapshot> snapshots,
            Map<UUID, String> categoryNames,
            Map<UUID, User> users
    ) {
        private static final SettlementLookup EMPTY =
                new SettlementLookup(Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
    }
}
