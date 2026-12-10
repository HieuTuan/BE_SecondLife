package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.SystemWalletLalamoveSettleRequest;
import com.secondlife.secondlife.dto.response.SystemWalletTransactionResponse;
import com.secondlife.secondlife.entity.InspectionFeeSettlement;
import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.CreditPurchase;
import com.secondlife.secondlife.entity.LalamovePayment;
import com.secondlife.secondlife.entity.LalamovePaymentAllocation;
import com.secondlife.secondlife.entity.Shipment;
import com.secondlife.secondlife.entity.SystemWallet;
import com.secondlife.secondlife.entity.SystemWalletStatementEntry;
import com.secondlife.secondlife.entity.SystemWalletTransaction;
import com.secondlife.secondlife.enums.InspectionSettlementOutcome;
import com.secondlife.secondlife.enums.SystemWalletDeltaAction;
import com.secondlife.secondlife.enums.SystemWalletFundCategory;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.mapper.SystemWalletMapper;
import com.secondlife.secondlife.repository.LalamovePaymentAllocationRepository;
import com.secondlife.secondlife.repository.LalamovePaymentRepository;
import com.secondlife.secondlife.repository.ShipmentRepository;
import com.secondlife.secondlife.repository.SystemOrderFundsRepository;
import com.secondlife.secondlife.repository.SystemWalletRepository;
import com.secondlife.secondlife.repository.SystemWalletStatementRepository;
import com.secondlife.secondlife.repository.SystemWalletTransactionRepository;
import com.secondlife.secondlife.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SystemWalletServiceImplTest {

    @Mock
    private SystemWalletRepository wallets;
    @Mock
    private SystemOrderFundsRepository funds;
    @Mock
    private SystemWalletTransactionRepository transactions;
    @Mock
    private SystemWalletStatementRepository statement;
    @Mock
    private SystemWalletMapper systemWalletMapper;
    @Mock
    private WalletService userWallets;
    @Mock
    private ShipmentRepository shipmentRepository;
    @Mock
    private LalamovePaymentRepository lalamovePaymentRepository;
    @Mock
    private LalamovePaymentAllocationRepository allocationRepository;

    @InjectMocks
    private SystemWalletServiceImpl service;

    private SystemWallet wallet;
    private UUID inspectionId;
    private InspectionOrder order;

    @BeforeEach
    void setUp() {
        wallet = new SystemWallet();
        wallet.setId(SystemWallet.MAIN);
        wallet.setHeldBalance(new BigDecimal("15000.00"));
        wallet.setShippingBalance(new BigDecimal("114660.00"));
        wallet.setRevenueBalance(BigDecimal.ZERO);

        inspectionId = UUID.randomUUID();
        order = new InspectionOrder();
        order.setId(inspectionId);
        order.setReturnShippingReserveFee(new BigDecimal("60060.00"));

        lenient().when(wallets.findByIdForUpdate(SystemWallet.MAIN)).thenReturn(Optional.of(wallet));
        lenient().when(transactions.save(any(SystemWalletTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void settleInspectionFeesKeepsOutboundShippingInsideShippingBalanceAndRefundsReserve() {
        var balances = mock(SystemWalletTransactionRepository.InspectionBalances.class);
        when(balances.getHeld()).thenReturn(new BigDecimal("15000.00"));
        when(balances.getShipping()).thenReturn(new BigDecimal("114660.00"));
        when(transactions.getInspectionBalances(inspectionId)).thenReturn(balances);

        var settlement = new InspectionFeeSettlement();
        settlement.setInspectionOrder(order);
        settlement.setOutcome(InspectionSettlementOutcome.PASSED_PURCHASED);
        settlement.setCenterPayoutAmount(new BigDecimal("15000.00"));
        settlement.setBuyerRefundAmount(new BigDecimal("30030.00"));
        settlement.setSellerRefundAmount(new BigDecimal("30030.00"));
        settlement.setSellerCompensationAmount(BigDecimal.ZERO);
        settlement.setPlatformRetainedAmount(BigDecimal.ZERO);
        settlement.setSellerAdditionalCollected(BigDecimal.ZERO);
        settlement.setOutboundShippingAllocated(new BigDecimal("54600.00"));
        settlement.setReturnReserveAllocated(BigDecimal.ZERO);

        service.settleInspectionFees(settlement);

        assertEquals(0, BigDecimal.ZERO.compareTo(wallet.getHeldBalance()));
        // Only unused reserve 60,060 is refunded; outbound shipping 54,600 stays in shippingBalance ("Phí vận chuyển đã thu").
        assertEquals(0, new BigDecimal("54600.00").compareTo(wallet.getShippingBalance()));
    }

    @Test
    void settleInspectionReturnAndDebtPaymentKeepCarrierShippingInShippingBalanceAndRefundOnlyExcess() {
        wallet.setHeldBalance(BigDecimal.ZERO);
        wallet.setShippingBalance(new BigDecimal("99600.00")); // 54,600 outbound + 36,000 reserve + 9,000 top-up

        var balances = mock(SystemWalletTransactionRepository.InspectionBalances.class);
        when(balances.getHeld()).thenReturn(BigDecimal.ZERO);
        when(balances.getShipping()).thenReturn(new BigDecimal("99600.00"));
        when(transactions.getInspectionBalances(inspectionId)).thenReturn(balances);
        when(transactions.getSettledInspectionOutboundShipping(inspectionId)).thenReturn(new BigDecimal("54600.00"));

        // Actual fee 40,000 -> refund 5,000 excess back to users, keep 40,000 + 54,600 inside shippingBalance.
        service.settleInspectionReturn(inspectionId, new BigDecimal("40000.00"), BigDecimal.ZERO, new BigDecimal("5000.00"));

        assertEquals(0, new BigDecimal("94600.00").compareTo(wallet.getShippingBalance()));

        // Subsequent manual debt payment adds to shippingBalance without being wiped out.
        service.recordInspectionReturnCollection(inspectionId, new BigDecimal("4200.00"), true);
        assertEquals(0, new BigDecimal("98800.00").compareTo(wallet.getShippingBalance()));
        verify(wallets, atLeastOnce()).save(wallet);
    }

    @Test
    void settleLalamoveShipmentsDeductsShippingBalanceAndRecordsImmutableTraceableEntries() {
        UUID orderId1 = UUID.randomUUID();
        UUID orderId2 = UUID.randomUUID();
        UUID shipmentId1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID shipmentId2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID paymentId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        Shipment shipment1 = deliveredLalamoveShipment(shipmentId1, orderId1, null, "LLM-001", new BigDecimal("40000.00"));
        Shipment shipment2 = deliveredLalamoveShipment(shipmentId2, null, inspectionId, "LLM-002", new BigDecimal("35000.00"));

        LalamovePayment payment = new LalamovePayment();
        payment.setId(paymentId);
        payment.setPaymentCode("LLM-PAY-001");
        payment.setStatus("RECORDED");

        LalamovePaymentAllocation allocation = new LalamovePaymentAllocation();
        allocation.setShipmentId(shipmentId1);
        allocation.setLalamovePaymentId(paymentId);
        allocation.setAllocatedAmount(new BigDecimal("40000.00"));

        when(shipmentRepository.findByIdForUpdate(shipmentId1)).thenReturn(Optional.of(shipment1));
        when(shipmentRepository.findByIdForUpdate(shipmentId2)).thenReturn(Optional.of(shipment2));
        when(transactions.existsByShipmentIdAndType(any(), eq(SystemWalletTransactionType.LALAMOVE_SETTLEMENT)))
                .thenReturn(false);
        when(allocationRepository.findByShipmentIdInOrderByCreatedAtAsc(anyCollection()))
                .thenReturn(List.of(allocation));
        when(lalamovePaymentRepository.findAllById(anyCollection())).thenReturn(List.of(payment));
        when(transactions.findShippingPayments(anyCollection())).thenReturn(List.of());
        when(transactions.save(any(SystemWalletTransaction.class))).thenAnswer(inv -> {
            SystemWalletTransaction tx = inv.getArgument(0);
            if (tx.getId() == null) {
                tx.setId(tx.getShipmentId().equals(shipmentId1) ? 101L : 102L);
            }
            return tx;
        });

        var result = service.settleLalamoveShipments(
                new SystemWalletLalamoveSettleRequest(
                        List.of(shipmentId2, shipmentId1),
                        "BILL-2026-12-001",
                        null,
                        "Đối soát cước Lalamove tháng 12"
                ),
                adminId
        );

        assertEquals(2, result.settledCount());
        assertEquals(0, new BigDecimal("75000.00").compareTo(result.totalSettledAmount()));
        assertEquals(0, new BigDecimal("114660.00").compareTo(result.shippingBalanceBefore()));
        assertEquals(0, new BigDecimal("39660.00").compareTo(result.shippingBalanceAfter()));
        assertEquals(0, new BigDecimal("39660.00").compareTo(wallet.getShippingBalance()));
        assertEquals("BILL-2026-12-001", result.settlementReference());
        assertEquals(adminId, result.settledBy());
        assertEquals(2, result.entries().size());
        assertEquals(SystemWalletTransactionType.LALAMOVE_SETTLEMENT, result.entries().getFirst().type());
        assertEquals(SystemWalletFundCategory.CARRIER_PAYOUT, result.entries().getFirst().fundCategory());
        assertEquals(SystemWalletDeltaAction.MINUS, result.entries().getFirst().deltaAction());
        assertEquals("LLM-002", result.entries().getFirst().lalamoveOrderCode());
        assertEquals("LLM-PAY-001", result.entries().get(1).lalamovePaymentCode());

        ArgumentCaptor<SystemWalletTransaction> txCaptor = ArgumentCaptor.forClass(SystemWalletTransaction.class);
        verify(transactions, times(2)).save(txCaptor.capture());
        SystemWalletTransaction savedFirst = txCaptor.getAllValues().getFirst();
        assertEquals(shipmentId2, savedFirst.getShipmentId());
        assertEquals(new BigDecimal("-35000.00"), savedFirst.getShippingDelta());
        assertEquals(new BigDecimal("35000.00"), savedFirst.getCarrierFee());
        assertEquals(adminId, savedFirst.getSettledBy());
    }

    @Test
    void settleLalamoveShipmentsRejectsDuplicateOrAlreadySettledOrInvalidShipments() {
        UUID shipmentId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        assertThrows(BadRequestException.class, () -> service.settleLalamoveShipments(
                new SystemWalletLalamoveSettleRequest(List.of(shipmentId, shipmentId), "BILL-DUP", null, null),
                adminId
        ));

        Shipment alreadySettled = deliveredLalamoveShipment(shipmentId, UUID.randomUUID(), null, "LLM-DUP", new BigDecimal("20000.00"));
        when(shipmentRepository.findByIdForUpdate(shipmentId)).thenReturn(Optional.of(alreadySettled));
        when(transactions.existsByShipmentIdAndType(shipmentId, SystemWalletTransactionType.LALAMOVE_SETTLEMENT))
                .thenReturn(true);

        assertThrows(ConflictException.class, () -> service.settleLalamoveShipments(
                new SystemWalletLalamoveSettleRequest(List.of(shipmentId), "BILL-DUP", null, null),
                adminId
        ));

        Shipment cashShipment = deliveredLalamoveShipment(shipmentId, UUID.randomUUID(), null, "LLM-CASH", new BigDecimal("20000.00"));
        cashShipment.setCashPayerId(UUID.randomUUID());
        when(shipmentRepository.findByIdForUpdate(shipmentId)).thenReturn(Optional.of(cashShipment));

        assertThrows(ConflictException.class, () -> service.settleLalamoveShipments(
                new SystemWalletLalamoveSettleRequest(List.of(shipmentId), "BILL-CASH", null, null),
                adminId
        ));
    }

    @Test
    void settleLalamoveShipmentsRejectsInsufficientShippingBalance() {
        wallet.setShippingBalance(new BigDecimal("10000.00"));
        UUID shipmentId = UUID.randomUUID();
        Shipment shipment = deliveredLalamoveShipment(shipmentId, UUID.randomUUID(), null, "LLM-LOW", new BigDecimal("50000.00"));
        when(shipmentRepository.findByIdForUpdate(shipmentId)).thenReturn(Optional.of(shipment));
        when(transactions.existsByShipmentIdAndType(shipmentId, SystemWalletTransactionType.LALAMOVE_SETTLEMENT))
                .thenReturn(false);

        assertThrows(ConflictException.class, () -> service.settleLalamoveShipments(
                new SystemWalletLalamoveSettleRequest(List.of(shipmentId), "BILL-LOW", null, null),
                UUID.randomUUID()
        ));

        verify(transactions, never()).save(any());
    }

    @Test
    void getPendingLalamoveSettlementsComputesUserDifferenceAndPaymentCodes() {
        UUID orderId = UUID.randomUUID();
        UUID shipmentId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        Shipment shipment = deliveredLalamoveShipment(shipmentId, orderId, null, "LLM-P01", new BigDecimal("38000.00"));
        shipment.setPodUrl("https://cdn.example/pod.jpg");

        var paymentProjection = mock(SystemWalletTransactionRepository.ShippingPayment.class);
        when(paymentProjection.getOrderId()).thenReturn(orderId);
        when(paymentProjection.getInspectionOrderId()).thenReturn(null);
        when(paymentProjection.getShippingFee()).thenReturn(new BigDecimal("45000.00"));

        LalamovePayment payment = new LalamovePayment();
        payment.setId(paymentId);
        payment.setPaymentCode("LLM-PAY-777");
        payment.setStatus("RECORDED");

        LalamovePaymentAllocation allocation = new LalamovePaymentAllocation();
        allocation.setShipmentId(shipmentId);
        allocation.setLalamovePaymentId(paymentId);

        when(shipmentRepository.findPendingSystemWalletLalamoveSettlements(eq("SELLER_TO_BUYER"), eq("LLM"), any()))
                .thenReturn(new PageImpl<>(List.of(shipment)));
        when(transactions.findShippingPayments(anyCollection())).thenReturn(List.of(paymentProjection));
        when(allocationRepository.findByShipmentIdInOrderByCreatedAtAsc(anyCollection()))
                .thenReturn(List.of(allocation));
        when(lalamovePaymentRepository.findAllById(anyCollection())).thenReturn(List.of(payment));

        var result = service.getPendingLalamoveSettlements(" SELLER_TO_BUYER ", " LLM ", PageRequest.of(0, 20));
        assertEquals(1, result.getTotalElements());
        var item = result.getContent().getFirst();
        assertEquals(0, new BigDecimal("38000.00").compareTo(item.effectiveFee()));
        assertEquals(0, new BigDecimal("45000.00").compareTo(item.userShippingCollected()));
        assertEquals(0, new BigDecimal("7000.00").compareTo(item.feeDifference()));
        assertEquals(List.of("LLM-PAY-777"), item.linkedLalamovePaymentCodes());
        assertEquals("https://cdn.example/pod.jpg", item.podUrl());
    }

    @Test
    void getTransactionsEnrichesLalamoveTraceInfo() {
        UUID orderId = UUID.randomUUID();
        UUID shipmentId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        SystemWalletStatementEntry entry = mock(SystemWalletStatementEntry.class);
        when(entry.getEntryId()).thenReturn("99-1");
        when(entry.getId()).thenReturn(99L);
        when(entry.getOrderId()).thenReturn(orderId);
        when(entry.getShipmentId()).thenReturn(shipmentId);
        when(entry.getLalamovePaymentId()).thenReturn(paymentId);
        when(entry.getType()).thenReturn(SystemWalletTransactionType.LALAMOVE_SETTLEMENT);
        when(entry.getFundCategory()).thenReturn(SystemWalletFundCategory.CARRIER_PAYOUT);
        when(entry.getDeltaAction()).thenReturn(SystemWalletDeltaAction.MINUS);
        when(entry.getTotalDelta()).thenReturn(new BigDecimal("42000.00"));
        when(entry.getShippingDelta()).thenReturn(new BigDecimal("-42000.00"));
        when(entry.getSettlementReference()).thenReturn("BILL-99");

        Shipment shipment = deliveredLalamoveShipment(shipmentId, orderId, null, "LLM-TRACE-99", new BigDecimal("42000.00"));
        shipment.setShareLink("https://share.lalamove.com/trace");
        shipment.setPodUrl("https://pod.lalamove.com/pod.png");

        LalamovePayment payment = new LalamovePayment();
        payment.setId(paymentId);
        payment.setPaymentCode("LLM-PAY-99");
        payment.setStatus("RECORDED");

        when(statement.search(any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(entry)));
        when(transactions.findShippingPayments(anyCollection())).thenReturn(List.of());
        when(shipmentRepository.findAllById(anyCollection())).thenReturn(List.of(shipment));
        when(lalamovePaymentRepository.findAllById(anyCollection())).thenReturn(List.of(payment));

        SystemWalletMapper realMapper = new SystemWalletMapper(Mappers.getMapper(SystemWalletMapper.Delegate.class));
        when(systemWalletMapper.toTransactionResponse(any(), any(), any())).thenAnswer(inv ->
                realMapper.toTransactionResponse(
                        inv.getArgument(0),
                        inv.getArgument(1),
                        inv.getArgument(2)
                ));

        Page<SystemWalletTransactionResponse> page = service.getTransactions(null, null, null, null, PageRequest.of(0, 20));
        assertEquals(1, page.getTotalElements());
        SystemWalletTransactionResponse row = page.getContent().getFirst();
        assertNotNull(row);
        assertEquals(shipmentId, row.shipmentId());
        assertEquals(paymentId, row.lalamovePaymentId());
        assertEquals("LLM-PAY-99", row.lalamovePaymentCode());
        assertEquals("LLM-TRACE-99", row.lalamoveOrderCode());
        assertEquals("COMPLETED", row.lalamoveProviderStatus());
        assertEquals("https://share.lalamove.com/trace", row.lalamoveShareLink());
        assertEquals("https://pod.lalamove.com/pod.png", row.lalamovePodUrl());
        assertEquals(0, new BigDecimal("42000.00").compareTo(row.lalamoveActualFee()));
        assertEquals("BILL-99", row.settlementReference());
    }

    @Test
    void recordCreditPurchaseRevenueCreditsRevenueBalance() {
        wallet.setRevenueBalance(new BigDecimal("100000.00"));
        CreditPurchase purchase = new CreditPurchase();
        purchase.setId(UUID.randomUUID());
        purchase.setFinalFee(new BigDecimal("25000.00"));

        when(transactions.save(any(SystemWalletTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        service.recordCreditPurchaseRevenue(purchase);

        assertEquals(0, new BigDecimal("125000.00").compareTo(wallet.getRevenueBalance()));
        ArgumentCaptor<SystemWalletTransaction> captor = ArgumentCaptor.forClass(SystemWalletTransaction.class);
        verify(transactions).save(captor.capture());
        SystemWalletTransaction saved = captor.getValue();
        assertEquals(purchase.getId(), saved.getCreditPurchaseId());
        assertEquals(SystemWalletTransactionType.CREDIT_PURCHASE_REVENUE, saved.getType());
        assertEquals(0, new BigDecimal("25000.00").compareTo(saved.getRevenueDelta()));
    }

    @Test
    void getWalletReturnsRevenueBreakdownAndEstimatedNetProfit() {
        wallet.setHeldBalance(new BigDecimal("500000.00"));
        wallet.setShippingBalance(new BigDecimal("100000.00"));
        wallet.setRevenueBalance(new BigDecimal("450000.00"));

        when(wallets.findById(SystemWallet.MAIN)).thenReturn(Optional.of(wallet));
        when(transactions.getInspectionHeldBalance()).thenReturn(new BigDecimal("100000.00"));
        when(transactions.getTotalHubPaid()).thenReturn(new BigDecimal("80000.00"));
        when(transactions.getPackageRevenueBalance()).thenReturn(new BigDecimal("150000.00"));
        when(transactions.getCreditPurchaseRevenueBalance()).thenReturn(new BigDecimal("50000.00"));
        when(transactions.getOrderCommissionRevenueBalance()).thenReturn(new BigDecimal("200000.00"));
        when(transactions.getInspectionRetainedRevenueBalance()).thenReturn(new BigDecimal("50000.00"));
        when(transactions.getTotalUnfundedExpense()).thenReturn(new BigDecimal("30000.00"));

        SystemWalletMapper realMapper = new SystemWalletMapper(Mappers.getMapper(SystemWalletMapper.Delegate.class));
        when(systemWalletMapper.toResponse(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> realMapper.toResponse(
                        inv.getArgument(0), inv.getArgument(1), inv.getArgument(2), inv.getArgument(3),
                        inv.getArgument(4), inv.getArgument(5), inv.getArgument(6), inv.getArgument(7)));

        var resp = service.getWallet();
        assertEquals(0, new BigDecimal("450000.00").compareTo(resp.revenueBalance()));
        assertEquals(0, new BigDecimal("50000.00").compareTo(resp.creditPurchaseRevenueBalance()));
        assertEquals(0, new BigDecimal("200000.00").compareTo(resp.orderCommissionRevenueBalance()));
        assertEquals(0, new BigDecimal("50000.00").compareTo(resp.inspectionRetainedRevenueBalance()));
        assertEquals(0, new BigDecimal("30000.00").compareTo(resp.totalUnfundedExpense()));
        assertEquals(0, new BigDecimal("420000.00").compareTo(resp.estimatedNetProfit()));
    }

    @Test
    void autoSettleLalamoveShipmentIfPossibleDeductsBalanceAndSkipsWhenInsufficient() {
        wallet.setShippingBalance(new BigDecimal("100000.00"));
        UUID shipmentId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        Shipment shipment = deliveredLalamoveShipment(shipmentId, UUID.randomUUID(), null, "LLM-AUTO-1", new BigDecimal("45000.00"));

        when(shipmentRepository.findByIdForUpdate(shipmentId)).thenReturn(Optional.of(shipment));
        when(transactions.existsByShipmentIdAndType(shipmentId, SystemWalletTransactionType.LALAMOVE_SETTLEMENT))
                .thenReturn(false);
        when(transactions.save(any(SystemWalletTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        service.autoSettleLalamoveShipmentIfPossible(shipmentId, paymentId, "LLM-PAY-20261209-AUTO");

        assertEquals(0, new BigDecimal("55000.00").compareTo(wallet.getShippingBalance()));
        ArgumentCaptor<SystemWalletTransaction> captor = ArgumentCaptor.forClass(SystemWalletTransaction.class);
        verify(transactions).save(captor.capture());
        assertEquals("LLM-PAY-20261209-AUTO", captor.getValue().getSettlementReference());
        assertEquals(paymentId, captor.getValue().getLalamovePaymentId());

        // Insufficient balance -> skip gracefully without throwing or changing balance
        UUID lowBalanceShipmentId = UUID.randomUUID();
        Shipment expensive = deliveredLalamoveShipment(lowBalanceShipmentId, UUID.randomUUID(), null, "LLM-AUTO-2", new BigDecimal("90000.00"));
        when(shipmentRepository.findByIdForUpdate(lowBalanceShipmentId)).thenReturn(Optional.of(expensive));
        when(transactions.existsByShipmentIdAndType(lowBalanceShipmentId, SystemWalletTransactionType.LALAMOVE_SETTLEMENT))
                .thenReturn(false);

        service.autoSettleLalamoveShipmentIfPossible(lowBalanceShipmentId, UUID.randomUUID(), "LLM-PAY-LOW");
        assertEquals(0, new BigDecimal("55000.00").compareTo(wallet.getShippingBalance()));
    }

    private Shipment deliveredLalamoveShipment(UUID shipmentId, UUID orderId, UUID inspectionOrderId,
                                               String orderCode, BigDecimal actualFee) {
        Shipment shipment = new Shipment();
        shipment.setId(shipmentId);
        shipment.setProvider("LALAMOVE");
        shipment.setOrderId(orderId);
        shipment.setInspectionOrderId(inspectionOrderId);
        shipment.setLeg("SELLER_TO_BUYER");
        shipment.setStatus("DELIVERED");
        shipment.setProviderStatus("COMPLETED");
        shipment.setOrderCode(orderCode);
        shipment.setClientOrderCode("SL-" + orderCode);
        shipment.setQuotedFee(actualFee);
        shipment.setActualFee(actualFee);
        shipment.setDeliveredAt(Instant.now());
        shipment.setCreatedAt(Instant.now());
        return shipment;
    }
}
