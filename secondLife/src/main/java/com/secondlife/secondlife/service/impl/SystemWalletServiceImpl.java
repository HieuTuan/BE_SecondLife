package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.common.FinanceFormatUtils;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.SystemWalletLalamoveSettleRequest;
import com.secondlife.secondlife.dto.response.SystemWalletBalanceDetails;
import com.secondlife.secondlife.dto.response.SystemWalletBalanceDetails.Entry;
import com.secondlife.secondlife.dto.response.SystemWalletBalanceDetails.Fund;
import com.secondlife.secondlife.dto.response.SystemWalletLalamoveSettlementResultResponse;
import com.secondlife.secondlife.dto.response.SystemWalletPendingLalamoveShipmentResponse;
import com.secondlife.secondlife.dto.response.SystemWalletResponse;
import com.secondlife.secondlife.dto.response.SystemWalletTransactionResponse;
import com.secondlife.secondlife.entity.CreditPurchase;
import com.secondlife.secondlife.entity.InspectionFeeSettlement;
import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.LalamovePayment;
import com.secondlife.secondlife.entity.LalamovePaymentAllocation;
import com.secondlife.secondlife.entity.Order;
import com.secondlife.secondlife.entity.Shipment;
import com.secondlife.secondlife.entity.SystemOrderFunds;
import com.secondlife.secondlife.entity.SystemWallet;
import com.secondlife.secondlife.entity.SystemWalletStatementEntry;
import com.secondlife.secondlife.entity.SystemWalletTransaction;
import com.secondlife.secondlife.entity.TopupPackagePurchase;
import com.secondlife.secondlife.enums.EscrowStatus;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.enums.SystemWalletDeltaAction;
import com.secondlife.secondlife.enums.SystemWalletFundCategory;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.mapper.SystemWalletMapper;
import com.secondlife.secondlife.repository.LalamovePaymentAllocationRepository;
import com.secondlife.secondlife.repository.LalamovePaymentRepository;
import com.secondlife.secondlife.repository.ShipmentRepository;
import com.secondlife.secondlife.repository.SystemOrderFundsRepository;
import com.secondlife.secondlife.repository.SystemWalletRepository;
import com.secondlife.secondlife.repository.SystemWalletStatementRepository;
import com.secondlife.secondlife.repository.SystemWalletTransactionRepository;
import com.secondlife.secondlife.service.SystemWalletService;
import com.secondlife.secondlife.service.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SystemWalletServiceImpl implements SystemWalletService {

    private static final DateTimeFormatter SETTLE_CODE_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private static final Set<String> SETTLEABLE_SHIPMENT_STATUSES = Set.of("DELIVERED", "COMPLETED");
    private static final Set<String> CANCELLED_SHIPMENT_STATUSES = Set.of("CANCELLED", "CANCELED", "FAILED", "REJECTED", "EXPIRED");

    private final SystemWalletRepository wallets;
    private final SystemOrderFundsRepository funds;
    private final SystemWalletTransactionRepository transactions;
    private final SystemWalletStatementRepository statement;
    private final SystemWalletMapper systemWalletMapper;
    private final WalletService userWallets;
    private final ShipmentRepository shipmentRepository;
    private final LalamovePaymentRepository lalamovePaymentRepository;
    private final LalamovePaymentAllocationRepository allocationRepository;

    // Callers lock the order first, then this wallet, then the user's wallet, in one transaction.
    @Override @Transactional(propagation = Propagation.MANDATORY)
    public void hold(Order order) {
        var wallet = lock();
        if (order.getEscrowStatus() != EscrowStatus.HELD || funds.existsById(order.getId()))
            throw new ConflictException("Order payment is already accounted for or escrow is not HELD");
        var product = money(order.getFinalPrice());
        var shipping = money(order.getShippingFee());
        if (product.signum() == 0) throw new ConflictException("Order price must be positive");
        var allocation = new SystemOrderFunds();
        allocation.setOrderId(order.getId()); allocation.setProductHeld(product); allocation.setShippingHeld(shipping);
        funds.save(allocation);
        record(wallet, order, SystemWalletTransactionType.PAYMENT_HOLD, product, shipping, BigDecimal.ZERO);
    }

    @Override @Transactional(propagation = Propagation.MANDATORY)
    public void release(Order order, BigDecimal platformCommission, BigDecimal sellerPayout) {
        var wallet = lock();
        var allocation = allocation(order);
        var commission = money(platformCommission);
        var payout = money(sellerPayout);
        if (order.getStatus() != OrderStatus.DELIVERED || order.getEscrowStatus() != EscrowStatus.HELD
                || order.getShippingDeliveredAt() == null
                || allocation.getProductHeld().compareTo(order.getFinalPrice()) != 0
                || commission.add(payout).compareTo(allocation.getProductHeld()) != 0)
            throw new ConflictException("Settlement does not match the order's held funds");
        BigDecimal product = allocation.getProductHeld();
        allocation.setProductHeld(BigDecimal.ZERO); funds.save(allocation);
        record(wallet, order, SystemWalletTransactionType.SETTLEMENT, product.negate(), BigDecimal.ZERO, commission);
    }

    @Override @Transactional(propagation = Propagation.MANDATORY)
    public void refund(Order order, BigDecimal amount) {
        var wallet = lock();
        var allocation = allocation(order);
        var refund = money(amount);
        var product = allocation.getProductHeld();
        var shipping = refund.subtract(product);
        if ((order.getEscrowStatus() != EscrowStatus.HELD && order.getEscrowStatus() != EscrowStatus.FROZEN)
                || product.signum() <= 0 || product.compareTo(order.getFinalPrice()) != 0
                || shipping.signum() < 0 || shipping.compareTo(allocation.getShippingHeld()) > 0)
            throw new ConflictException("Refund exceeds the order's held funds");
        allocation.setProductHeld(BigDecimal.ZERO);
        allocation.setShippingHeld(allocation.getShippingHeld().subtract(shipping)); funds.save(allocation);
        record(wallet, order, SystemWalletTransactionType.REFUND, product.negate(), shipping.negate(), BigDecimal.ZERO);
    }

    @Override @Transactional(propagation = Propagation.MANDATORY)
    public BigDecimal collectReturnShippingFee(Order order, BigDecimal fee, UUID shipmentId) {
        if (order.getStatus() != OrderStatus.CANCELLED || order.getEscrowStatus() != EscrowStatus.REFUNDED)
            throw new ConflictException("Return shipping collection requires a refunded order");
        var amount = money(fee);
        // Acquire MAIN before touching the seller wallet, including when assessing a pending fee on retry.
        var wallet = lock();
        BigDecimal collected = userWallets.collectReturnShippingFee(order.getSeller().getId(), amount, shipmentId);
        if (collected.signum() > 0)
            record(wallet, order, SystemWalletTransactionType.RETURN_SHIPPING_FEE,
                    BigDecimal.ZERO, collected, BigDecimal.ZERO);
        return collected;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void holdInspectionFee(InspectionOrder order, boolean buyer, BigDecimal feeShare, BigDecimal deposit) {
        if (order.isCashShippingSimulation() || feeShare.add(deposit).signum() == 0) {
            return;
        }
        UUID inspectionId = order.getId();
        boolean otherPartyPaid = buyer
                ? order.getSellerPaidAt() != null && inspectionAmount(order.getSellerFeeShare()).signum() > 0
                : order.getBuyerPaidAt() != null && inspectionAmount(order.getBuyerFeeShare())
                        .add(inspectionAmount(order.getBuyerCommitmentDeposit())).signum() > 0;
        // Payments made before the ledger was introduced cannot be split safely from new deposits.
        if (otherPartyPaid && !transactions.existsByInspectionOrderId(inspectionId)) {
            return;
        }

        BigDecimal shippingTotal = inspectionAmount(order.getShippingFee())
                .add(inspectionAmount(order.getReturnShippingReserveFee()));
        BigDecimal buyerShipping = buyerShippingShare(order, shippingTotal);
        BigDecimal shipping = (buyer ? buyerShipping : shippingTotal.subtract(buyerShipping)).min(feeShare);
        BigDecimal held = feeShare.add(deposit).subtract(shipping);
        recordInspection(lock(), inspectionId, buyer ? InspectionEntry.BUYER_PAYMENT : InspectionEntry.SELLER_PAYMENT,
                held, shipping, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean lockInspectionFunds(UUID inspectionOrderId) {
        if (!transactions.existsByInspectionOrderId(inspectionOrderId)) {
            return false;
        }
        lock();
        return true;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void settleInspectionFees(InspectionFeeSettlement settlement) {
        InspectionOrder order = settlement.getInspectionOrder();
        UUID inspectionId = order.getId();
        var wallet = lock();
        var balances = transactions.getInspectionBalances(inspectionId);
        BigDecimal refunds = settlement.getBuyerRefundAmount().add(settlement.getSellerRefundAmount());
        BigDecimal shippingRefund = switch (settlement.getOutcome()) {
            case PAYMENT_EXPIRED, CANCELLED_BEFORE_INSPECTION -> balances.getShipping();
            case PASSED_PURCHASED -> inspectionAmount(order.getReturnShippingReserveFee());
            case FAILED_INSPECTION, PASSED_BUYER_DEFAULTED, PRE_LISTING_PASSED -> BigDecimal.ZERO;
        };
        BigDecimal heldRefund = refunds.subtract(shippingRefund);
        BigDecimal payout = settlement.getCenterPayoutAmount().add(settlement.getSellerCompensationAmount());
        BigDecimal commission = settlement.getPlatformRetainedAmount();
        BigDecimal supplemental = settlement.getSellerAdditionalCollected();
        BigDecimal heldSupplement = heldRefund.add(payout).add(commission).subtract(balances.getHeld())
                .max(BigDecimal.ZERO).min(supplemental);
        BigDecimal shippingSupplement = supplemental.subtract(heldSupplement);
        BigDecimal heldAfterRefund = balances.getHeld().add(heldSupplement).subtract(heldRefund);
        BigDecimal shippingAfterRefund = balances.getShipping().add(shippingSupplement).subtract(shippingRefund);
        if (heldRefund.signum() < 0 || heldAfterRefund.signum() < 0 || shippingAfterRefund.signum() < 0) {
            throw new ConflictException("Inspection refund exceeds its funded balance");
        }

        BigDecimal fundedPayout = payout.min(heldAfterRefund);
        BigDecimal fundedCommission = commission.min(heldAfterRefund.subtract(fundedPayout));
        BigDecimal outbound = settlement.getOutboundShippingAllocated();
        BigDecimal fundedShipping = outbound.min(shippingAfterRefund);
        if (heldAfterRefund.compareTo(fundedPayout.add(fundedCommission)) != 0
                || shippingAfterRefund.subtract(fundedShipping).compareTo(settlement.getReturnReserveAllocated()) > 0) {
            throw new ConflictException("Inspection settlement does not reconcile with its funded balance");
        }

        recordInspection(wallet, inspectionId, InspectionEntry.SELLER_SETTLEMENT_PAYMENT, heldSupplement,
                shippingSupplement, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        recordInspection(wallet, inspectionId, InspectionEntry.FEE_REFUND, heldRefund.negate(),
                shippingRefund.negate(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        recordInspection(wallet, inspectionId, InspectionEntry.FEE_SETTLEMENT, fundedPayout.add(fundedCommission).negate(),
                BigDecimal.ZERO, fundedCommission, outbound,
                payout.subtract(fundedPayout).add(outbound.subtract(fundedShipping)));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordInspectionReturnCollection(UUID inspectionId, BigDecimal amount, boolean debtPayment) {
        if (amount.signum() == 0) return;
        var wallet = lock();
        recordInspection(wallet, inspectionId, debtPayment ? InspectionEntry.RETURN_DEBT_PAYMENT : InspectionEntry.RETURN_TOP_UP,
                BigDecimal.ZERO, amount, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void settleInspectionReturn(UUID inspectionId, BigDecimal carrierFee, BigDecimal sellerCollected,
                                       BigDecimal reserveRefund) {
        var wallet = lock();
        var balances = transactions.getInspectionBalances(inspectionId);
        BigDecimal retainedOutbound = transactions.getSettledInspectionOutboundShipping(inspectionId);
        BigDecimal availableShipping = balances.getShipping()
                .subtract(retainedOutbound == null ? BigDecimal.ZERO : retainedOutbound)
                .add(sellerCollected);
        BigDecimal fundedShipping = carrierFee.min(availableShipping.subtract(reserveRefund).max(BigDecimal.ZERO));
        if (balances.getHeld().signum() != 0 || availableShipping.subtract(fundedShipping).compareTo(reserveRefund) != 0) {
            throw new ConflictException("Inspection return does not reconcile with its funded reserve");
        }

        recordInspection(wallet, inspectionId, InspectionEntry.SELLER_RETURN_PAYMENT, BigDecimal.ZERO, sellerCollected,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        recordInspection(wallet, inspectionId, InspectionEntry.RETURN_SHIPPING, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, carrierFee, carrierFee.subtract(fundedShipping));
        recordInspection(wallet, inspectionId, InspectionEntry.RETURN_REFUND, BigDecimal.ZERO, reserveRefund.negate(),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    private BigDecimal buyerShippingShare(InspectionOrder order, BigDecimal shipping) {
        return order.buyerShareOf(shipping).min(inspectionAmount(order.getBuyerFeeShare()));
    }

    private BigDecimal inspectionAmount(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : money(amount);
    }

    private void recordInspection(SystemWallet wallet, UUID inspectionId, InspectionEntry entry,
                                  BigDecimal held, BigDecimal shipping, BigDecimal revenue,
                                  BigDecimal carrierFee, BigDecimal unfundedExpense) {
        if (held.signum() == 0 && shipping.signum() == 0 && revenue.signum() == 0
                && carrierFee.signum() == 0 && unfundedExpense.signum() == 0) {
            return;
        }
        var event = new SystemWalletTransaction();
        event.setInspectionOrderId(inspectionId);
        event.setInspectionEntry(entry.name());
        event.setType(entry.type);
        event.setCarrierFee(carrierFee);
        event.setUnfundedExpense(unfundedExpense);
        record(wallet, event, held, shipping, revenue);
    }

    private enum InspectionEntry {
        BUYER_PAYMENT(SystemWalletTransactionType.INSPECTION_HOLD),
        SELLER_PAYMENT(SystemWalletTransactionType.INSPECTION_HOLD),
        SELLER_SETTLEMENT_PAYMENT(SystemWalletTransactionType.INSPECTION_HOLD),
        SELLER_RETURN_PAYMENT(SystemWalletTransactionType.INSPECTION_HOLD),
        RETURN_TOP_UP(SystemWalletTransactionType.INSPECTION_HOLD),
        RETURN_DEBT_PAYMENT(SystemWalletTransactionType.INSPECTION_HOLD),
        RETURN_DEBT_RECOVERY(SystemWalletTransactionType.INSPECTION_RETURN_SHIPPING),
        FEE_SETTLEMENT(SystemWalletTransactionType.INSPECTION_SETTLEMENT),
        FEE_REFUND(SystemWalletTransactionType.INSPECTION_REFUND),
        RETURN_SHIPPING(SystemWalletTransactionType.INSPECTION_RETURN_SHIPPING),
        RETURN_REFUND(SystemWalletTransactionType.INSPECTION_REFUND);

        private final SystemWalletTransactionType type;

        InspectionEntry(SystemWalletTransactionType type) {
            this.type = type;
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockForPackagePurchase() {
        lock();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordPackageRevenue(TopupPackagePurchase purchase) {
        recordRevenueReceipt(
                purchase.getId(),
                purchase.getPrice(),
                SystemWalletTransactionType.PACKAGE_REVENUE,
                event -> event.setTopupPackagePurchaseId(purchase.getId()),
                "Package revenue requires a paid purchase receipt"
        );
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordCreditPurchaseRevenue(CreditPurchase purchase) {
        recordRevenueReceipt(
                purchase.getId(),
                purchase.getFinalFee(),
                SystemWalletTransactionType.CREDIT_PURCHASE_REVENUE,
                event -> event.setCreditPurchaseId(purchase.getId()),
                "Credit purchase revenue requires a paid purchase receipt"
        );
    }

    private void recordRevenueReceipt(UUID receiptId, BigDecimal price,
                                      SystemWalletTransactionType type,
                                      Consumer<SystemWalletTransaction> attachReference,
                                      String errorMessage) {
        BigDecimal amount = money(price);
        if (receiptId == null || amount.signum() == 0) {
            throw new ConflictException(errorMessage);
        }

        var event = new SystemWalletTransaction();
        attachReference.accept(event);
        event.setType(type);
        record(lock(), event, BigDecimal.ZERO, BigDecimal.ZERO, amount);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockForCreditPurchase() {
        lock();
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SystemWalletResponse getWallet() {
        var wallet = wallets.findById(SystemWallet.MAIN)
                .orElseThrow(() -> new ConflictException("System wallet is not initialized"));
        return systemWalletMapper.toResponse(
                wallet,
                transactions.getInspectionHeldBalance(),
                transactions.getTotalHubPaid(),
                transactions.getPackageRevenueBalance(),
                transactions.getCreditPurchaseRevenueBalance(),
                transactions.getOrderCommissionRevenueBalance(),
                transactions.getInspectionRetainedRevenueBalance(),
                transactions.getTotalUnfundedExpense()
        );
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SystemWalletBalanceDetails getBalanceDetails(Fund fund, Pageable pageable) {
        var wallet = wallets.findById(SystemWallet.MAIN)
                .orElseThrow(() -> new ConflictException("System wallet is not initialized"));
        if (fund == Fund.PRODUCT_ESCROW) {
            var page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                    Sort.by(Sort.Order.desc("productHeld"), Sort.Order.asc("orderId")));
            var rows = funds.findByProductHeldGreaterThan(BigDecimal.ZERO, page)
                    .map(allocation -> new Entry(allocation.getOrderId(), null, allocation.getProductHeld(), null, null));
            var balance = wallet.getHeldBalance().subtract(transactions.getInspectionHeldBalance());
            return new SystemWalletBalanceDetails(balance, funds.getTotalProductHeld(), null, null,
                    wallet.getUpdatedAt(), PageResponse.from(rows));
        }

        var page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        var rows = transactions.findShippingOrderBalances(page)
                .map(item -> new Entry(item.getOrderId(), item.getInspectionOrderId(), item.getAmount(),
                        item.getCredited(), item.getDebited()));
        var shipping = transactions.getShippingTotals();
        return new SystemWalletBalanceDetails(wallet.getShippingBalance(),
                shipping.getCredited().subtract(shipping.getDebited()), shipping.getCredited(), shipping.getDebited(),
                wallet.getUpdatedAt(), PageResponse.from(rows));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<SystemWalletTransactionResponse> getTransactions(
            SystemWalletTransactionType type, Boolean hasShipping, UUID orderId,
            SystemWalletFundCategory fundCategory, Pageable pageable) {
        Sort sort = pageable.getSort();
        if (sort.getOrderFor("id") == null) {
            sort = sort.and(Sort.by(Sort.Direction.DESC, "id"));
        }
        if (sort.getOrderFor("lineNumber") == null) {
            sort = sort.and(Sort.by("lineNumber"));
        }
        Pageable sortedPage = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
        var page = statement.search(type, hasShipping, orderId, fundCategory, sortedPage);
        if (page.isEmpty()) {
            return page.map(entry -> systemWalletMapper.toTransactionResponse(entry, BigDecimal.ZERO));
        }

        List<SystemWalletStatementEntry> entries = page.getContent();
        Map<OrderReference, BigDecimal> shippingPaid = loadShippingPayments(collectEntryOrderIds(entries));
        Map<String, SystemWalletMapper.LalamoveTraceInfo> traceByEntryId = buildEntryLalamoveTraces(entries);
        Map<UUID, LalamovePayment> directPaymentsById = loadDirectPayments(entries);

        return page.map(entry -> {
            BigDecimal userShipping = resolveEntryUserShipping(entry, shippingPaid);
            SystemWalletMapper.LalamoveTraceInfo trace = resolveEntryTrace(entry, traceByEntryId, directPaymentsById);
            return systemWalletMapper.toTransactionResponse(entry, userShipping, trace);
        });
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<SystemWalletPendingLalamoveShipmentResponse> getPendingLalamoveSettlements(String leg, String q, Pageable pageable) {
        Page<Shipment> page = shipmentRepository.findPendingSystemWalletLalamoveSettlements(
                FinanceFormatUtils.trimToNull(leg),
                FinanceFormatUtils.trimToNull(q),
                pageable
        );
        if (page.isEmpty()) {
            return Page.empty(pageable);
        }

        List<Shipment> shipments = page.getContent();
        Map<OrderReference, BigDecimal> shippingPaid = loadShippingPayments(collectShipmentOrderIds(shipments));
        Map<UUID, List<LalamovePayment>> recordedPaymentsByShipment = loadRecordedPaymentsByShipment(
                shipments.stream().map(Shipment::getId).collect(Collectors.toSet()),
                List.of()
        );

        return page.map(shipment -> toPendingSettlementResponse(shipment, shippingPaid, recordedPaymentsByShipment));
    }

    @Override
    @Transactional
    public SystemWalletLalamoveSettlementResultResponse settleLalamoveShipments(SystemWalletLalamoveSettleRequest request, UUID actorId) {
        if (request == null || request.shipmentIds() == null || request.shipmentIds().isEmpty()) {
            throw new BadRequestException("Danh sách vận đơn cần quyết toán không được để trống");
        }
        String requestedRef = FinanceFormatUtils.trimToNull(request.settlementReference());
        String note = FinanceFormatUtils.trimToNull(request.note());

        Set<UUID> uniqueIds = new LinkedHashSet<>(request.shipmentIds());
        if (uniqueIds.size() != request.shipmentIds().size()) {
            throw new BadRequestException("Danh sách vận đơn có mã trùng lặp");
        }

        // Lock SystemWallet.MAIN first to align lock hierarchy across services, then lock shipments in UUID order.
        SystemWallet wallet = lock();
        BigDecimal shippingBalanceBefore = FinanceFormatUtils.scaleMoney(wallet.getShippingBalance());

        LalamovePayment explicitPayment = resolveActiveExplicitPayment(request.lalamovePaymentId());
        Map<UUID, Shipment> lockedShipments = lockAndValidateShipments(uniqueIds);

        BigDecimal totalSettledAmount = BigDecimal.ZERO;
        for (Shipment shipment : lockedShipments.values()) {
            totalSettledAmount = totalSettledAmount.add(effectiveLalamoveFee(shipment));
        }
        totalSettledAmount = FinanceFormatUtils.scaleMoney(totalSettledAmount);
        if (wallet.getShippingBalance().compareTo(totalSettledAmount) < 0) {
            throw new ConflictException("Số dư quỹ cước vận chuyển trong ví hệ thống không đủ để quyết toán");
        }

        Map<UUID, List<LalamovePayment>> recordedPaymentsByShipment = loadRecordedPaymentsByShipment(uniqueIds, List.of());
        Map<OrderReference, BigDecimal> shippingPaid = loadShippingPayments(collectShipmentOrderIds(lockedShipments.values()));

        String settlementReference = resolveEffectiveSettlementReference(
                requestedRef, explicitPayment, request.shipmentIds(), recordedPaymentsByShipment);

        List<SystemWalletTransactionResponse> recordedEntries = new ArrayList<>(request.shipmentIds().size());
        for (UUID shipmentId : request.shipmentIds()) {
            Shipment shipment = lockedShipments.get(shipmentId);
            BigDecimal fee = effectiveLalamoveFee(shipment);
            List<LalamovePayment> linkedPayments = recordedPaymentsByShipment.getOrDefault(shipmentId, List.of());
            LalamovePayment chosenPayment = explicitPayment != null
                    ? explicitPayment
                    : (linkedPayments.isEmpty() ? null : linkedPayments.getFirst());

            SystemWalletTransaction tx = new SystemWalletTransaction();
            tx.setOrderId(shipment.getOrderId());
            tx.setInspectionOrderId(shipment.getInspectionOrderId());
            tx.setShipmentId(shipment.getId());
            tx.setLalamovePaymentId(chosenPayment != null ? chosenPayment.getId() : null);
            tx.setSettlementReference(settlementReference);
            tx.setSettlementNote(note);
            tx.setSettledBy(actorId);
            tx.setType(SystemWalletTransactionType.LALAMOVE_SETTLEMENT);
            tx.setCarrierFee(fee);
            tx.setUnfundedExpense(BigDecimal.ZERO);

            SystemWalletTransaction saved = recordAndReturn(wallet, tx, BigDecimal.ZERO, fee.negate(), BigDecimal.ZERO);
            SystemWalletMapper.LalamoveTraceInfo trace = buildTraceInfo(shipment, chosenPayment, linkedPayments);
            BigDecimal userShipping = resolveShipmentUserShipping(shipment, shippingPaid);
            recordedEntries.add(toSettledTransactionResponse(saved, fee, userShipping, trace));
        }

        return new SystemWalletLalamoveSettlementResultResponse(
                recordedEntries.size(),
                totalSettledAmount,
                shippingBalanceBefore,
                FinanceFormatUtils.scaleMoney(wallet.getShippingBalance()),
                settlementReference,
                note,
                actorId,
                wallet.getUpdatedAt(),
                recordedEntries
        );
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void autoSettleLalamoveShipmentIfPossible(UUID shipmentId, UUID lalamovePaymentId, String paymentCode) {
        if (shipmentId == null) {
            return;
        }
        SystemWallet wallet = lock();
        Shipment shipment = shipmentRepository.findByIdForUpdate(shipmentId).orElse(null);
        if (shipment == null
                || !"LALAMOVE".equalsIgnoreCase(shipment.getProvider())
                || shipment.getCashPayerId() != null
                || (shipment.getOrderId() == null && shipment.getInspectionOrderId() == null)) {
            return;
        }
        String status = shipment.getStatus() == null ? "" : shipment.getStatus().trim().toUpperCase(Locale.ROOT);
        if (!SETTLEABLE_SHIPMENT_STATUSES.contains(status)) {
            return;
        }
        if (transactions.existsByShipmentIdAndType(shipmentId, SystemWalletTransactionType.LALAMOVE_SETTLEMENT)) {
            return;
        }
        BigDecimal fee = effectiveLalamoveFee(shipment);
        if (fee.signum() <= 0) {
            return;
        }
        if (wallet.getShippingBalance().compareTo(fee) < 0) {
            log.warn("Skip auto SystemWallet Lalamove settlement for shipment {}: shipping_balance ({}) < fee ({}). Kept in pending queue.",
                    shipmentId, wallet.getShippingBalance(), fee);
            return;
        }

        String effectiveRef = FinanceFormatUtils.trimToNull(paymentCode);
        if (effectiveRef == null) {
            effectiveRef = generateAutoSettlementCode();
        }

        SystemWalletTransaction tx = new SystemWalletTransaction();
        tx.setOrderId(shipment.getOrderId());
        tx.setInspectionOrderId(shipment.getInspectionOrderId());
        tx.setShipmentId(shipment.getId());
        tx.setLalamovePaymentId(lalamovePaymentId);
        tx.setSettlementReference(effectiveRef);
        tx.setSettlementNote("Tự động quyết toán cước Lalamove khi vận đơn hoàn tất");
        tx.setSettledBy(null);
        tx.setType(SystemWalletTransactionType.LALAMOVE_SETTLEMENT);
        tx.setCarrierFee(fee);
        tx.setUnfundedExpense(BigDecimal.ZERO);

        recordAndReturn(wallet, tx, BigDecimal.ZERO, fee.negate(), BigDecimal.ZERO);
        log.info("Auto-settled Lalamove shipment {} (-{} VND) from SystemWallet.shippingBalance with ref {}",
                shipmentId, fee, effectiveRef);
    }

    private String resolveEffectiveSettlementReference(String requestedRef,
                                                       LalamovePayment explicitPayment,
                                                       List<UUID> shipmentIds,
                                                       Map<UUID, List<LalamovePayment>> recordedPaymentsByShipment) {
        if (requestedRef != null) {
            return requestedRef;
        }
        if (explicitPayment != null && FinanceFormatUtils.trimToNull(explicitPayment.getPaymentCode()) != null) {
            return explicitPayment.getPaymentCode();
        }
        if (shipmentIds.size() == 1) {
            List<LalamovePayment> linked = recordedPaymentsByShipment.getOrDefault(shipmentIds.getFirst(), List.of());
            if (!linked.isEmpty() && FinanceFormatUtils.trimToNull(linked.getFirst().getPaymentCode()) != null) {
                return linked.getFirst().getPaymentCode();
            }
        }
        return generateAutoSettlementCode();
    }

    private String generateAutoSettlementCode() {
        String datePart = SETTLE_CODE_DATE_FORMAT.format(Instant.now());
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        return "LLM-SETTLE-" + datePart + "-" + suffix;
    }

    private LalamovePayment resolveActiveExplicitPayment(UUID lalamovePaymentId) {
        if (lalamovePaymentId == null) {
            return null;
        }
        LalamovePayment payment = lalamovePaymentRepository.findById(lalamovePaymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chứng từ thanh toán Lalamove"));
        if ("CANCELLED".equalsIgnoreCase(payment.getStatus())) {
            throw new ConflictException("Chứng từ thanh toán Lalamove đã bị hủy");
        }
        return payment;
    }

    private Map<UUID, Shipment> lockAndValidateShipments(Collection<UUID> shipmentIds) {
        List<UUID> sortedIds = shipmentIds.stream()
                .sorted(Comparator.comparing(UUID::toString))
                .toList();
        Map<UUID, Shipment> locked = new HashMap<>(sortedIds.size());
        for (UUID shipmentId : sortedIds) {
            Shipment shipment = shipmentRepository.findByIdForUpdate(shipmentId)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy vận đơn: " + shipmentId));
            validateSettleableShipment(shipment);
            locked.put(shipmentId, shipment);
        }
        return locked;
    }

    private void validateSettleableShipment(Shipment shipment) {
        if (!"LALAMOVE".equalsIgnoreCase(shipment.getProvider())) {
            throw new BadRequestException("Vận đơn không thuộc nhà vận chuyển Lalamove: " + shipment.getId());
        }
        String normalizedStatus = shipment.getStatus() == null ? "" : shipment.getStatus().trim().toUpperCase();
        if (!SETTLEABLE_SHIPMENT_STATUSES.contains(normalizedStatus)) {
            throw new ConflictException("Chỉ có thể quyết toán vận đơn Lalamove đã giao xong (DELIVERED/COMPLETED)");
        }
        if (shipment.getCashPayerId() != null) {
            throw new ConflictException("Vận đơn trả tiền mặt trực tiếp không thuộc quỹ ví hệ thống");
        }
        if (shipment.getOrderId() == null && shipment.getInspectionOrderId() == null) {
            throw new ConflictException("Vận đơn thiếu liên kết đơn hàng hoặc đơn kiểm định");
        }
        if (transactions.existsByShipmentIdAndType(shipment.getId(), SystemWalletTransactionType.LALAMOVE_SETTLEMENT)) {
            throw new ConflictException("Vận đơn đã được quyết toán vào ví hệ thống trước đó");
        }
        BigDecimal rawFee = rawLalamoveFee(shipment);
        if (rawFee == null || rawFee.signum() <= 0) {
            throw new ConflictException("Vận đơn chưa có cước Lalamove hợp lệ để quyết toán");
        }
    }

    private BigDecimal rawLalamoveFee(Shipment shipment) {
        return shipment.getActualFee() != null ? shipment.getActualFee() : shipment.getQuotedFee();
    }

    private BigDecimal effectiveLalamoveFee(Shipment shipment) {
        return FinanceFormatUtils.scaleMoney(rawLalamoveFee(shipment));
    }

    private SystemWalletPendingLalamoveShipmentResponse toPendingSettlementResponse(
            Shipment shipment,
            Map<OrderReference, BigDecimal> shippingPaid,
            Map<UUID, List<LalamovePayment>> recordedPaymentsByShipment) {
        BigDecimal effectiveFee = effectiveLalamoveFee(shipment);
        BigDecimal userShippingCollected = FinanceFormatUtils.scaleMoney(resolveShipmentUserShipping(shipment, shippingPaid));
        List<String> linkedCodes = recordedPaymentsByShipment.getOrDefault(shipment.getId(), List.of()).stream()
                .map(LalamovePayment::getPaymentCode)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        return new SystemWalletPendingLalamoveShipmentResponse(
                shipment.getId(),
                shipment.getOrderId(),
                shipment.getInspectionOrderId(),
                shipment.getLeg(),
                shipment.getStatus(),
                shipment.getProviderStatus(),
                shipment.getOrderCode(),
                shipment.getClientOrderCode(),
                shipment.getShareLink(),
                shipment.getPodUrl(),
                shipment.getQuotedFee() != null ? FinanceFormatUtils.scaleMoney(shipment.getQuotedFee()) : null,
                shipment.getActualFee() != null ? FinanceFormatUtils.scaleMoney(shipment.getActualFee()) : null,
                effectiveFee,
                userShippingCollected,
                userShippingCollected.subtract(effectiveFee),
                linkedCodes,
                shipment.getDeliveredAt(),
                shipment.getCreatedAt()
        );
    }

    private Set<UUID> collectEntryOrderIds(Collection<SystemWalletStatementEntry> entries) {
        Set<UUID> orderIds = new HashSet<>();
        for (SystemWalletStatementEntry entry : entries) {
            if (entry.getOrderId() != null) {
                orderIds.add(entry.getOrderId());
            }
            if (entry.getInspectionOrderId() != null) {
                orderIds.add(entry.getInspectionOrderId());
            }
        }
        return orderIds;
    }

    private Set<UUID> collectShipmentOrderIds(Collection<Shipment> shipments) {
        Set<UUID> orderIds = new HashSet<>();
        for (Shipment shipment : shipments) {
            if (shipment.getOrderId() != null) {
                orderIds.add(shipment.getOrderId());
            }
            if (shipment.getInspectionOrderId() != null) {
                orderIds.add(shipment.getInspectionOrderId());
            }
        }
        return orderIds;
    }

    private Map<OrderReference, BigDecimal> loadShippingPayments(Set<UUID> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        return transactions.findShippingPayments(orderIds).stream().collect(Collectors.toMap(
                payment -> new OrderReference(payment.getOrderId(), payment.getInspectionOrderId()),
                SystemWalletTransactionRepository.ShippingPayment::getShippingFee,
                BigDecimal::add
        ));
    }

    private BigDecimal resolveEntryUserShipping(SystemWalletStatementEntry entry, Map<OrderReference, BigDecimal> shippingPaid) {
        return shippingPaid.getOrDefault(new OrderReference(entry.getOrderId(), entry.getInspectionOrderId()), BigDecimal.ZERO);
    }

    private BigDecimal resolveShipmentUserShipping(Shipment shipment, Map<OrderReference, BigDecimal> shippingPaid) {
        UUID primaryOrderId = shipment.getOrderId() != null ? shipment.getOrderId() : shipment.getInspectionOrderId();
        BigDecimal direct = shippingPaid.get(new OrderReference(primaryOrderId, shipment.getInspectionOrderId()));
        if (direct != null) {
            return direct;
        }
        if (shipment.getInspectionOrderId() != null) {
            BigDecimal inspectionLevel = shippingPaid.get(
                    new OrderReference(shipment.getInspectionOrderId(), shipment.getInspectionOrderId())
            );
            if (inspectionLevel != null) {
                return inspectionLevel;
            }
        }
        if (shipment.getOrderId() != null) {
            return shippingPaid.getOrDefault(new OrderReference(shipment.getOrderId(), null), BigDecimal.ZERO);
        }
        return BigDecimal.ZERO;
    }

    private Map<String, SystemWalletMapper.LalamoveTraceInfo> buildEntryLalamoveTraces(List<SystemWalletStatementEntry> entries) {
        Set<UUID> directShipmentIds = new HashSet<>();
        Set<UUID> orderIdsForTrace = new HashSet<>();
        for (SystemWalletStatementEntry entry : entries) {
            if (entry.getShipmentId() != null) {
                directShipmentIds.add(entry.getShipmentId());
            } else if (shouldAttachLalamoveTrace(entry)) {
                if (entry.getOrderId() != null) {
                    orderIdsForTrace.add(entry.getOrderId());
                }
                if (entry.getInspectionOrderId() != null) {
                    orderIdsForTrace.add(entry.getInspectionOrderId());
                }
            }
        }
        if (directShipmentIds.isEmpty() && orderIdsForTrace.isEmpty()) {
            return Map.of();
        }

        Map<UUID, Shipment> shipmentsById = new HashMap<>();
        if (!directShipmentIds.isEmpty()) {
            for (Shipment shipment : shipmentRepository.findAllById(directShipmentIds)) {
                shipmentsById.put(shipment.getId(), shipment);
            }
        }
        List<Shipment> orderShipments = orderIdsForTrace.isEmpty()
                ? List.of()
                : shipmentRepository.findLalamoveShipmentsByOrderIds(orderIdsForTrace);
        for (Shipment shipment : orderShipments) {
            shipmentsById.putIfAbsent(shipment.getId(), shipment);
        }
        if (shipmentsById.isEmpty()) {
            return Map.of();
        }

        Set<UUID> directPaymentIds = entries.stream()
                .map(SystemWalletStatementEntry::getLalamovePaymentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, List<LalamovePayment>> recordedPaymentsByShipment = loadRecordedPaymentsByShipment(
                shipmentsById.keySet(),
                directPaymentIds
        );

        Map<String, SystemWalletMapper.LalamoveTraceInfo> result = new HashMap<>();
        for (SystemWalletStatementEntry entry : entries) {
            if (!shouldAttachLalamoveTrace(entry) && entry.getShipmentId() == null) {
                continue;
            }
            Shipment matched = entry.getShipmentId() != null
                    ? shipmentsById.get(entry.getShipmentId())
                    : pickMatchingShipment(entry, orderShipments);
            if (matched == null) {
                continue;
            }
            List<LalamovePayment> linked = recordedPaymentsByShipment.getOrDefault(matched.getId(), List.of());
            LalamovePayment preferredPayment = linked.isEmpty() ? null : linked.getFirst();
            SystemWalletMapper.LalamoveTraceInfo trace = buildTraceInfo(matched, preferredPayment, linked);
            if (entry.getEntryId() != null) {
                result.put(entry.getEntryId(), trace);
            }
        }
        return result;
    }

    private Map<UUID, LalamovePayment> loadDirectPayments(List<SystemWalletStatementEntry> entries) {
        Set<UUID> directPaymentIds = new HashSet<>();
        for (SystemWalletStatementEntry entry : entries) {
            if (entry.getLalamovePaymentId() != null) {
                directPaymentIds.add(entry.getLalamovePaymentId());
            }
        }
        if (directPaymentIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, LalamovePayment> paymentsById = new HashMap<>();
        for (LalamovePayment payment : lalamovePaymentRepository.findAllById(directPaymentIds)) {
            if (!"CANCELLED".equalsIgnoreCase(payment.getStatus())) {
                paymentsById.put(payment.getId(), payment);
            }
        }
        return paymentsById;
    }

    private SystemWalletMapper.LalamoveTraceInfo resolveEntryTrace(
            SystemWalletStatementEntry entry,
            Map<String, SystemWalletMapper.LalamoveTraceInfo> traceByEntryId,
            Map<UUID, LalamovePayment> directPaymentsById) {
        SystemWalletMapper.LalamoveTraceInfo trace = entry.getEntryId() != null
                ? traceByEntryId.get(entry.getEntryId())
                : null;
        if (entry.getLalamovePaymentId() == null) {
            return trace != null ? trace : SystemWalletMapper.LalamoveTraceInfo.EMPTY;
        }
        LalamovePayment directPayment = directPaymentsById.get(entry.getLalamovePaymentId());
        if (directPayment == null) {
            return trace != null ? trace : SystemWalletMapper.LalamoveTraceInfo.EMPTY;
        }
        if (trace == null) {
            return new SystemWalletMapper.LalamoveTraceInfo(
                    entry.getShipmentId(),
                    directPayment.getId(),
                    directPayment.getPaymentCode(),
                    null, null, null, null, null
            );
        }
        return new SystemWalletMapper.LalamoveTraceInfo(
                trace.shipmentId(),
                directPayment.getId(),
                directPayment.getPaymentCode(),
                trace.lalamoveOrderCode(),
                trace.lalamoveProviderStatus(),
                trace.lalamoveShareLink(),
                trace.lalamovePodUrl(),
                trace.lalamoveActualFee()
        );
    }

    private boolean shouldAttachLalamoveTrace(SystemWalletStatementEntry entry) {
        if (entry.getShipmentId() != null || entry.getLalamovePaymentId() != null) {
            return true;
        }
        if (entry.getOrderId() == null && entry.getInspectionOrderId() == null) {
            return false;
        }
        return entry.getFundCategory() == SystemWalletFundCategory.USER_SHIPPING
                || entry.getFundCategory() == SystemWalletFundCategory.CARRIER_PAYOUT
                || (entry.getShippingDelta() != null && entry.getShippingDelta().signum() != 0)
                || (entry.getCarrierFee() != null && entry.getCarrierFee().signum() != 0);
    }

    private Shipment pickMatchingShipment(SystemWalletStatementEntry entry, List<Shipment> candidates) {
        List<Shipment> matched = candidates.stream()
                .filter(s -> (entry.getInspectionOrderId() != null && entry.getInspectionOrderId().equals(s.getInspectionOrderId()))
                        || (entry.getOrderId() != null && entry.getOrderId().equals(s.getOrderId()))
                        || (entry.getOrderId() != null && entry.getOrderId().equals(s.getInspectionOrderId())))
                .toList();
        if (matched.isEmpty()) {
            return null;
        }
        boolean expectReturnLeg = entry.getType() == SystemWalletTransactionType.RETURN_SHIPPING_FEE
                || entry.getType() == SystemWalletTransactionType.INSPECTION_RETURN_SHIPPING;
        return matched.stream()
                .filter(s -> !isCancelledShipmentStatus(s.getStatus()))
                .filter(s -> expectReturnLeg == isReturnLeg(s.getLeg()))
                .findFirst()
                .or(() -> matched.stream().filter(s -> !isCancelledShipmentStatus(s.getStatus())).findFirst())
                .orElseGet(matched::getFirst);
    }

    private boolean isCancelledShipmentStatus(String status) {
        return status != null && CANCELLED_SHIPMENT_STATUSES.contains(status.trim().toUpperCase());
    }

    private boolean isReturnLeg(String leg) {
        return (leg != null && leg.toUpperCase().contains("RETURN")) || "BUYER_TO_SELLER".equalsIgnoreCase(leg);
    }

    private Map<UUID, List<LalamovePayment>> loadRecordedPaymentsByShipment(
            Collection<UUID> shipmentIds,
            Collection<UUID> extraPaymentIds) {
        List<LalamovePaymentAllocation> allocations = shipmentIds.isEmpty()
                ? List.of()
                : allocationRepository.findByShipmentIdInOrderByCreatedAtAsc(shipmentIds);
        Set<UUID> paymentIds = new LinkedHashSet<>(extraPaymentIds);
        for (LalamovePaymentAllocation allocation : allocations) {
            if (allocation.getLalamovePaymentId() != null) {
                paymentIds.add(allocation.getLalamovePaymentId());
            }
        }
        if (paymentIds.isEmpty()) {
            return Map.of();
        }

        Map<UUID, LalamovePayment> activePayments = new HashMap<>();
        for (LalamovePayment payment : lalamovePaymentRepository.findAllById(paymentIds)) {
            if (!"CANCELLED".equalsIgnoreCase(payment.getStatus())) {
                activePayments.put(payment.getId(), payment);
            }
        }

        Map<UUID, List<LalamovePayment>> byShipment = new HashMap<>();
        for (LalamovePaymentAllocation allocation : allocations) {
            LalamovePayment payment = activePayments.get(allocation.getLalamovePaymentId());
            if (payment != null) {
                byShipment.computeIfAbsent(allocation.getShipmentId(), ignored -> new ArrayList<>()).add(payment);
            }
        }
        return byShipment;
    }

    private SystemWalletMapper.LalamoveTraceInfo buildTraceInfo(
            Shipment shipment,
            LalamovePayment primaryPayment,
            List<LalamovePayment> linkedPayments) {
        UUID paymentId = primaryPayment != null ? primaryPayment.getId() : null;
        String paymentCode = primaryPayment != null
                ? primaryPayment.getPaymentCode()
                : linkedPayments.stream()
                        .map(LalamovePayment::getPaymentCode)
                        .filter(Objects::nonNull)
                        .distinct()
                        .collect(Collectors.joining(", "));
        if (paymentCode != null && paymentCode.isBlank()) {
            paymentCode = null;
        }
        BigDecimal fee = rawLalamoveFee(shipment) != null ? effectiveLalamoveFee(shipment) : null;
        return new SystemWalletMapper.LalamoveTraceInfo(
                shipment.getId(),
                paymentId,
                paymentCode,
                shipment.getOrderCode(),
                shipment.getProviderStatus(),
                shipment.getShareLink(),
                shipment.getPodUrl(),
                fee
        );
    }

    private SystemWalletTransactionResponse toSettledTransactionResponse(
            SystemWalletTransaction tx,
            BigDecimal fee,
            BigDecimal userShippingFee,
            SystemWalletMapper.LalamoveTraceInfo trace) {
        UUID resolvedOrderId = tx.getOrderId() != null ? tx.getOrderId() : tx.getInspectionOrderId();
        String entryId = tx.getId() != null ? tx.getId() + "-1" : null;
        String description = "Quyết toán cước Lalamove " + fee.toPlainString() + " đ (Mã CT: " + tx.getSettlementReference() + ").";
        return new SystemWalletTransactionResponse(
                tx.getId(),
                resolvedOrderId,
                tx.getType(),
                tx.getHeldDelta(),
                tx.getShippingDelta(),
                tx.getRevenueDelta(),
                tx.getHeldBalanceAfter(),
                tx.getShippingBalanceAfter(),
                tx.getRevenueBalanceAfter(),
                tx.getCreatedAt(),
                tx.getInspectionOrderId(),
                tx.getCarrierFee(),
                tx.getUnfundedExpense(),
                entryId,
                SystemWalletFundCategory.CARRIER_PAYOUT,
                fee,
                SystemWalletDeltaAction.MINUS,
                userShippingFee,
                "Quyết toán cước vận chuyển trả Lalamove",
                description,
                tx.getTopupPackagePurchaseId(),
                tx.getShipmentId(),
                trace.lalamovePaymentId() != null ? trace.lalamovePaymentId() : tx.getLalamovePaymentId(),
                trace.lalamovePaymentCode(),
                trace.lalamoveOrderCode(),
                trace.lalamoveProviderStatus(),
                trace.lalamoveShareLink(),
                trace.lalamovePodUrl(),
                trace.lalamoveActualFee(),
                tx.getSettlementReference(),
                tx.getSettlementNote(),
                tx.getSettledBy(),
                tx.getCreditPurchaseId()
        );
    }

    private record OrderReference(UUID orderId, UUID inspectionOrderId) {
    }

    private SystemWallet lock() {
        return wallets.findByIdForUpdate(SystemWallet.MAIN).orElseThrow(() -> new ConflictException("System wallet is not initialized"));
    }

    private SystemOrderFunds allocation(Order order) {
        return funds.findById(order.getId()).orElseThrow(() -> new ConflictException("Order has no accounted escrow funds"));
    }

    private BigDecimal money(BigDecimal value) {
        if (value == null || value.signum() < 0) throw new ConflictException("Invalid order funds");
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private void record(SystemWallet wallet, Order order, SystemWalletTransactionType type,
                        BigDecimal held, BigDecimal shipping, BigDecimal revenue) {
        var event = new SystemWalletTransaction();
        event.setOrderId(order.getId());
        event.setType(type);
        record(wallet, event, held, shipping, revenue);
    }

    private void record(SystemWallet wallet, SystemWalletTransaction event,
                        BigDecimal held, BigDecimal shipping, BigDecimal revenue) {
        recordAndReturn(wallet, event, held, shipping, revenue);
    }

    private SystemWalletTransaction recordAndReturn(SystemWallet wallet, SystemWalletTransaction event,
                                                    BigDecimal held, BigDecimal shipping, BigDecimal revenue) {
        wallet.setHeldBalance(wallet.getHeldBalance().add(held));
        wallet.setShippingBalance(wallet.getShippingBalance().add(shipping));
        wallet.setRevenueBalance(wallet.getRevenueBalance().add(revenue));
        if (wallet.getHeldBalance().signum() < 0 || wallet.getShippingBalance().signum() < 0 || wallet.getRevenueBalance().signum() < 0)
            throw new ConflictException("System wallet balances are inconsistent with order funds");
        wallet.setUpdatedAt(Instant.now()); wallets.save(wallet);
        event.setHeldDelta(held); event.setShippingDelta(shipping); event.setRevenueDelta(revenue);
        event.setHeldBalanceAfter(wallet.getHeldBalance()); event.setShippingBalanceAfter(wallet.getShippingBalance());
        event.setRevenueBalanceAfter(wallet.getRevenueBalance()); event.setCreatedAt(wallet.getUpdatedAt());
        return transactions.save(event);
    }
}
