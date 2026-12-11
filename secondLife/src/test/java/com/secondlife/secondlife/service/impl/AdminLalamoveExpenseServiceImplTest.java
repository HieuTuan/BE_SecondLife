package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.config.LalamoveProperties;
import com.secondlife.secondlife.dto.request.LalamoveAllocationItemRequest;
import com.secondlife.secondlife.dto.request.LalamovePaymentAllocateRequest;
import com.secondlife.secondlife.dto.request.LalamovePaymentCreateRequest;
import com.secondlife.secondlife.dto.response.FundSourceTransactionResponse;
import com.secondlife.secondlife.dto.response.LalamoveExpenseSummaryResponse;
import com.secondlife.secondlife.dto.response.LalamovePaymentResponse;
import com.secondlife.secondlife.dto.response.ShipmentExpenseItemResponse;
import com.secondlife.secondlife.entity.LalamovePayment;
import com.secondlife.secondlife.entity.LalamovePaymentAllocation;
import com.secondlife.secondlife.entity.PlatformFundSourceAccount;
import com.secondlife.secondlife.entity.Shipment;
import com.secondlife.secondlife.enums.FundFlowDirection;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.FundSourceAccountStatus;
import com.secondlife.secondlife.enums.FundSourceAccountType;
import com.secondlife.secondlife.enums.FundSourcePurpose;
import com.secondlife.secondlife.enums.FundSourceTransactionType;
import com.secondlife.secondlife.enums.FundTransactionStatus;
import com.secondlife.secondlife.enums.FundTransferStatus;
import com.secondlife.secondlife.enums.LalamovePaymentModel;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.mapper.LalamoveExpenseMapper;
import com.secondlife.secondlife.repository.LalamovePaymentAllocationRepository;
import com.secondlife.secondlife.repository.LalamovePaymentRepository;
import com.secondlife.secondlife.repository.PlatformFundSourceAccountRepository;
import com.secondlife.secondlife.repository.ShipmentRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.FundSourceService;
import com.secondlife.secondlife.service.SystemWalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminLalamoveExpenseServiceImplTest {

    @Mock
    private ShipmentRepository shipmentRepository;
    @Mock
    private LalamovePaymentRepository lalamovePaymentRepository;
    @Mock
    private LalamovePaymentAllocationRepository allocationRepository;
    @Mock
    private PlatformFundSourceAccountRepository accountRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private FundSourceService fundSourceService;
    @Mock
    private SystemWalletService systemWalletService;

    private LalamoveProperties lalamoveProperties;
    private AdminLalamoveExpenseServiceImpl service;

    @BeforeEach
    void setUp() {
        lalamoveProperties = new LalamoveProperties();
        lalamoveProperties.setAutoRecordPerTripPayment(true);
        service = new AdminLalamoveExpenseServiceImpl(
                shipmentRepository,
                lalamovePaymentRepository,
                allocationRepository,
                accountRepository,
                userRepository,
                fundSourceService,
                systemWalletService,
                lalamoveProperties,
                new LalamoveExpenseMapper(Mappers.getMapper(LalamoveExpenseMapper.Delegate.class))
        );
    }

    @Test
    void getLalamoveExpenseSummary_separatesRecordedExpensePaidAndAllocated() {
        when(shipmentRepository.sumLalamoveEffectiveFeeInRange(any(), any())).thenReturn(new BigDecimal("1200000"));
        when(lalamovePaymentRepository.sumRecordedAmountInRange(any(), any())).thenReturn(new BigDecimal("2000000"));
        when(allocationRepository.sumAllocatedInPaymentRange(any(), any())).thenReturn(new BigDecimal("900000"));
        when(lalamovePaymentRepository.countByReconciliationStatusInRange(
                eq(FundReconciliationStatus.PENDING_RECONCILIATION), any(), any())).thenReturn(3L);

        LalamoveExpenseSummaryResponse summary = service.getLalamoveExpenseSummary(null, null);

        assertEquals(new BigDecimal("1200000.00"), summary.totalRecordedShippingExpense());
        assertEquals(new BigDecimal("2000000.00"), summary.totalActualLalamovePaid());
        assertEquals(new BigDecimal("900000.00"), summary.totalAllocatedToShipments());
        assertEquals(new BigDecimal("300000.00"), summary.totalUnpaidShippingExpense());
        assertEquals(new BigDecimal("1100000.00"), summary.unallocatedPrepaidAmount());
        assertEquals(3L, summary.pendingReconciliationCount());
        assertNotNull(summary.paymentModelNote());
    }

    @Test
    void recordLalamovePayment_createsPaymentFundOutflowAndAllocations() {
        UUID adminId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID shipmentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID fundTxId = UUID.randomUUID();

        PlatformFundSourceAccount account = new PlatformFundSourceAccount();
        account.setId(accountId);
        account.setInternalCode("SL-SRC-VCB-OUT-01");
        account.setBankName("Vietcombank");
        account.setAccountNumber("0123456789");
        account.setAccountHolderName("CONG TY SECONDLIFE");
        account.setPurpose(FundSourcePurpose.OUTFLOW_ONLY);
        account.setStatus(FundSourceAccountStatus.ACTIVE);

        Shipment shipment = new Shipment();
        shipment.setId(shipmentId);
        shipment.setOrderId(orderId);
        shipment.setProvider("LALAMOVE");
        shipment.setStatus("DELIVERED");
        shipment.setOrderCode("LLM-001");
        shipment.setActualFee(new BigDecimal("45000.00"));

        when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));
        when(shipmentRepository.findAllById(any())).thenReturn(List.of(shipment));
        when(allocationRepository.sumAllocatedByShipmentId(shipmentId)).thenReturn(BigDecimal.ZERO);
        when(lalamovePaymentRepository.save(any(LalamovePayment.class))).thenAnswer(inv -> {
            LalamovePayment p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            return p;
        });
        when(fundSourceService.recordLalamoveOutflow(
                any(), any(), eq(FundSourceTransactionType.LALAMOVE_TOPUP), eq(accountId),
                eq(new BigDecimal("1000000.00")), eq("FT-LLM-01"), any(), any(), any(), eq(shipmentId), eq(orderId), eq(adminId)))
                .thenReturn(new FundSourceTransactionResponse(
                        fundTxId, "SLFT-LLM-1", FundFlowDirection.OUTFLOW, FundSourceTransactionType.LALAMOVE_TOPUP,
                        "LALAMOVE_PAYMENT", UUID.randomUUID(), "SLLM-1", null, null,
                        accountId, "SL-SRC-VCB-OUT-01", "Vietcombank", "****6789", "CONG TY SECONDLIFE",
                        null, "LALAMOVE", null, null, null,
                        new BigDecimal("1000000.00"), "VND", "FT-LLM-01", "desc",
                        null, null, null, null, null, null, null, adminId, null, null,
                        FundTransferStatus.RECORDED, FundTransactionStatus.RECORDED,
                        FundReconciliationStatus.PENDING_RECONCILIATION, null, null, null, null,
                        Instant.now(), Instant.now(), List.of(), Instant.now(), null, null, orderId, shipmentId, UUID.randomUUID()
                ));
        when(allocationRepository.save(any(LalamovePaymentAllocation.class))).thenAnswer(inv -> {
            LalamovePaymentAllocation a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });
        when(userRepository.findAllById(any())).thenReturn(List.of());

        LalamovePaymentCreateRequest request = new LalamovePaymentCreateRequest(
                LalamovePaymentModel.PREPAID_TOPUP,
                accountId,
                new BigDecimal("1000000"),
                Instant.now(),
                "Lalamove Corporate",
                "FT-LLM-01",
                "INV-2026-11",
                null,
                "Nạp ví Lalamove tháng 11",
                List.of(new LalamoveAllocationItemRequest(shipmentId, new BigDecimal("45000"), "Chuyến giao hàng"))
        );

        LalamovePaymentResponse response = service.recordLalamovePayment(request, adminId);

        assertEquals(fundTxId, response.fundSourceTransactionId());
        assertEquals(new BigDecimal("1000000.00"), response.amount());
        assertEquals(new BigDecimal("45000.00"), response.allocatedAmount());
        assertEquals(new BigDecimal("955000.00"), response.unallocatedAmount());
        assertEquals(1, response.allocations().size());
        verify(fundSourceService).recordLalamoveOutflow(
                any(), any(), eq(FundSourceTransactionType.LALAMOVE_TOPUP), eq(accountId),
                eq(new BigDecimal("1000000.00")), eq("FT-LLM-01"), any(), any(), any(), eq(shipmentId), eq(orderId), eq(adminId));
    }

    @Test
    void allocateLalamovePayment_rejectsOverAllocationBeyondPaymentAmount() {
        UUID paymentId = UUID.randomUUID();
        LalamovePayment payment = new LalamovePayment();
        payment.setId(paymentId);
        payment.setAmount(new BigDecimal("100000.00"));
        payment.setStatus("RECORDED");

        when(lalamovePaymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(allocationRepository.sumAllocatedByPaymentId(paymentId)).thenReturn(new BigDecimal("70000.00"));

        LalamovePaymentAllocateRequest request = new LalamovePaymentAllocateRequest(
                List.of(new LalamoveAllocationItemRequest(UUID.randomUUID(), new BigDecimal("40000"), null))
        );

        assertThrows(BadRequestException.class, () -> service.allocateLalamovePayment(paymentId, request, UUID.randomUUID()));
    }

    @Test
    void allocateLalamovePayment_rejectsCancelledCashPayerNonLalamoveAndOverShipmentFee() {
        UUID paymentId = UUID.randomUUID();
        LalamovePayment payment = new LalamovePayment();
        payment.setId(paymentId);
        payment.setAmount(new BigDecimal("500000.00"));
        payment.setStatus("RECORDED");

        when(lalamovePaymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(allocationRepository.sumAllocatedByPaymentId(paymentId)).thenReturn(BigDecimal.ZERO);

        UUID cancelledId = UUID.randomUUID();
        Shipment cancelled = new Shipment();
        cancelled.setId(cancelledId);
        cancelled.setProvider("LALAMOVE");
        cancelled.setStatus("CANCELLED");
        cancelled.setActualFee(new BigDecimal("40000.00"));
        when(shipmentRepository.findAllById(any())).thenReturn(List.of(cancelled));
        assertThrows(BadRequestException.class, () -> service.allocateLalamovePayment(
                paymentId,
                new LalamovePaymentAllocateRequest(List.of(new LalamoveAllocationItemRequest(cancelledId, new BigDecimal("40000"), null))),
                UUID.randomUUID()));

        UUID cashId = UUID.randomUUID();
        Shipment cashShipment = new Shipment();
        cashShipment.setId(cashId);
        cashShipment.setProvider("LALAMOVE");
        cashShipment.setStatus("DELIVERED");
        cashShipment.setCashPayerId(UUID.randomUUID());
        cashShipment.setActualFee(new BigDecimal("40000.00"));
        when(shipmentRepository.findAllById(any())).thenReturn(List.of(cashShipment));
        assertThrows(BadRequestException.class, () -> service.allocateLalamovePayment(
                paymentId,
                new LalamovePaymentAllocateRequest(List.of(new LalamoveAllocationItemRequest(cashId, new BigDecimal("40000"), null))),
                UUID.randomUUID()));

        UUID deliveredId = UUID.randomUUID();
        Shipment delivered = new Shipment();
        delivered.setId(deliveredId);
        delivered.setProvider("LALAMOVE");
        delivered.setStatus("DELIVERED");
        delivered.setActualFee(new BigDecimal("40000.00"));
        when(shipmentRepository.findAllById(any())).thenReturn(List.of(delivered));
        when(allocationRepository.sumAllocatedByShipmentId(deliveredId)).thenReturn(new BigDecimal("30000.00"));
        assertThrows(BadRequestException.class, () -> service.allocateLalamovePayment(
                paymentId,
                new LalamovePaymentAllocateRequest(List.of(new LalamoveAllocationItemRequest(deliveredId, new BigDecimal("15000"), null))),
                UUID.randomUUID()));
    }

    @Test
    void cancelLalamovePayment_marksCancelledDeletesAllocationsAndCancelsOutflow() {
        UUID paymentId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        LalamovePayment payment = new LalamovePayment();
        payment.setId(paymentId);
        payment.setPaymentCode("SLLM-CANCEL-01");
        payment.setAmount(new BigDecimal("100000.00"));
        payment.setStatus("RECORDED");
        payment.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);

        when(lalamovePaymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(lalamovePaymentRepository.save(any(LalamovePayment.class))).thenAnswer(inv -> inv.getArgument(0));

        LalamovePaymentResponse response = service.cancelLalamovePayment(paymentId, "Hủy chứng từ nhập trùng", adminId);

        assertEquals("CANCELLED", response.status());
        assertEquals(FundReconciliationStatus.REVERSED, response.reconciliationStatus());
        verify(allocationRepository).deleteByLalamovePaymentId(paymentId);
        verify(fundSourceService).cancelLalamoveOutflow(paymentId, adminId, "Hủy chứng từ nhập trùng");
    }

    @Test
    void recordAutoPerTripPaymentIfAbsent_deliveredHappyPathCreatesPaymentOutflowAndAllocation() {
        UUID shipmentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID fundTxId = UUID.randomUUID();
        Instant deliveredAt = Instant.parse("2026-11-20T10:15:30Z");

        Shipment shipment = new Shipment();
        shipment.setId(shipmentId);
        shipment.setOrderId(orderId);
        shipment.setProvider("LALAMOVE");
        shipment.setStatus("DELIVERED");
        shipment.setOrderCode("LLM-SANDBOX-999");
        shipment.setActualFee(new BigDecimal("35000"));
        shipment.setQuotedFee(new BigDecimal("30000"));
        shipment.setDeliveredAt(deliveredAt);

        PlatformFundSourceAccount account = new PlatformFundSourceAccount();
        account.setId(accountId);
        account.setInternalCode("SL-LALAMOVE-PAY");
        account.setBankName("SecondLife Corporate Shipping Account (Lalamove)");
        account.setAccountNumber("SL-LALAMOVE-SANDBOX-01");
        account.setAccountHolderName("CONG TY SECONDLIFE - QUY CHI VAN CHUYEN");
        account.setAccountType(FundSourceAccountType.PAYMENT);
        account.setPurpose(FundSourcePurpose.OUTFLOW_ONLY);
        account.setStatus(FundSourceAccountStatus.ACTIVE);

        when(shipmentRepository.findById(shipmentId)).thenReturn(Optional.of(shipment));
        when(allocationRepository.sumAllocatedByShipmentId(shipmentId)).thenReturn(BigDecimal.ZERO);
        when(accountRepository.findByInternalCodeIgnoreCaseAndStatus("SL-LALAMOVE-PAY", FundSourceAccountStatus.ACTIVE))
                .thenReturn(Optional.of(account));
        when(lalamovePaymentRepository.save(any(LalamovePayment.class))).thenAnswer(inv -> {
            LalamovePayment p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(UUID.randomUUID());
            }
            return p;
        });
        when(fundSourceService.recordLalamoveOutflow(
                any(), any(), eq(FundSourceTransactionType.LALAMOVE_PAYMENT), eq(accountId),
                eq(new BigDecimal("35000.00")), eq("LLM-TRIP-LLM-SANDBOX-999"), any(), isNull(),
                eq(deliveredAt), eq(shipmentId), eq(orderId), isNull(), eq(FundReconciliationStatus.RECONCILED)))
                .thenReturn(new FundSourceTransactionResponse(
                        fundTxId, "SLFT-LLM-AUTO-1", FundFlowDirection.OUTFLOW, FundSourceTransactionType.LALAMOVE_PAYMENT,
                        "LALAMOVE_PAYMENT", UUID.randomUUID(), "SLLM-AUTO-1", null, null,
                        accountId, "SL-LALAMOVE-PAY", account.getBankName(), "****X-01", account.getAccountHolderName(),
                        null, "LALAMOVE", null, null, null,
                        new BigDecimal("35000.00"), "VND", "LLM-TRIP-LLM-SANDBOX-999", "desc",
                        null, null, null, null, null, null, null, null, null, null,
                        FundTransferStatus.RECORDED, FundTransactionStatus.RECORDED,
                        FundReconciliationStatus.RECONCILED, null, null, null, null,
                        deliveredAt, deliveredAt, List.of(), deliveredAt, null, null, orderId, shipmentId, UUID.randomUUID()
                ));
        when(allocationRepository.save(any(LalamovePaymentAllocation.class))).thenAnswer(inv -> inv.getArgument(0));

        service.recordAutoPerTripPaymentIfAbsent(shipmentId);

        ArgumentCaptor<LalamovePayment> paymentCaptor = ArgumentCaptor.forClass(LalamovePayment.class);
        verify(lalamovePaymentRepository, times(2)).save(paymentCaptor.capture());
        LalamovePayment finalPayment = paymentCaptor.getAllValues().get(1);
        assertEquals(LalamovePaymentModel.PER_TRIP, finalPayment.getPaymentModel());
        assertEquals("RECORDED", finalPayment.getStatus());
        assertEquals(FundReconciliationStatus.RECONCILED, finalPayment.getReconciliationStatus());
        assertEquals(new BigDecimal("35000.00"), finalPayment.getAmount());
        assertEquals(fundTxId, finalPayment.getFundSourceTransactionId());
        assertEquals("LLM-TRIP-LLM-SANDBOX-999", finalPayment.getExternalBankReference());

        ArgumentCaptor<LalamovePaymentAllocation> allocCaptor = ArgumentCaptor.forClass(LalamovePaymentAllocation.class);
        verify(allocationRepository).save(allocCaptor.capture());
        assertEquals(shipmentId, allocCaptor.getValue().getShipmentId());
        assertEquals(orderId, allocCaptor.getValue().getOrderId());
        assertEquals(new BigDecimal("35000.00"), allocCaptor.getValue().getAllocatedAmount());
    }

    @Test
    void recordAutoPerTripPaymentIfAbsent_skipsWhenAlreadyAllocated() {
        UUID shipmentId = UUID.randomUUID();
        Shipment shipment = new Shipment();
        shipment.setId(shipmentId);
        shipment.setProvider("LALAMOVE");
        shipment.setStatus("DELIVERED");
        shipment.setActualFee(new BigDecimal("35000"));

        when(shipmentRepository.findById(shipmentId)).thenReturn(Optional.of(shipment));
        when(allocationRepository.sumAllocatedByShipmentId(shipmentId)).thenReturn(new BigDecimal("35000.00"));

        service.recordAutoPerTripPaymentIfAbsent(shipmentId);

        verify(lalamovePaymentRepository, never()).save(any());
        verifyNoInteractions(fundSourceService);
        verify(allocationRepository, never()).save(any());
    }

    @Test
    void recordAutoPerTripPaymentIfAbsent_skipsWhenDisabledFlagIsFalse() {
        lalamoveProperties.setAutoRecordPerTripPayment(false);

        service.recordAutoPerTripPaymentIfAbsent(UUID.randomUUID());

        verifyNoInteractions(shipmentRepository, lalamovePaymentRepository, allocationRepository, accountRepository, fundSourceService);
    }

    @Test
    void recordAutoPerTripPaymentIfAbsent_skipsNonDeliveredOrCashPayerShipments() {
        UUID inTransitId = UUID.randomUUID();
        Shipment inTransit = new Shipment();
        inTransit.setId(inTransitId);
        inTransit.setProvider("LALAMOVE");
        inTransit.setStatus("PICKED");
        inTransit.setActualFee(new BigDecimal("25000"));
        when(shipmentRepository.findById(inTransitId)).thenReturn(Optional.of(inTransit));

        UUID cashShipmentId = UUID.randomUUID();
        Shipment cashShipment = new Shipment();
        cashShipment.setId(cashShipmentId);
        cashShipment.setProvider("LALAMOVE");
        cashShipment.setStatus("DELIVERED");
        cashShipment.setCashPayerId(UUID.randomUUID());
        cashShipment.setActualFee(new BigDecimal("25000"));
        when(shipmentRepository.findById(cashShipmentId)).thenReturn(Optional.of(cashShipment));

        service.recordAutoPerTripPaymentIfAbsent(inTransitId);
        service.recordAutoPerTripPaymentIfAbsent(cashShipmentId);

        verifyNoInteractions(lalamovePaymentRepository, allocationRepository, accountRepository, fundSourceService);
    }

    @Test
    void getLalamoveShipments_delegatesPaymentStateToRepositoryAndUsesDbTotalElements() {
        UUID shipmentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Shipment shipment = new Shipment();
        shipment.setId(shipmentId);
        shipment.setOrderId(orderId);
        shipment.setProvider("LALAMOVE");
        shipment.setLeg("SELLER_TO_BUYER");
        shipment.setStatus("DELIVERED");
        shipment.setOrderCode("LLM-PAGE-01");
        shipment.setActualFee(new BigDecimal("45000.00"));

        Pageable pageable = PageRequest.of(0, 1);
        Page<Shipment> dbPage = new PageImpl<>(List.of(shipment), pageable, 7L);

        when(shipmentRepository.searchLalamoveShipments(
                eq("DELIVERED"), eq("SELLER_TO_BUYER"), eq("UNPAID"), eq("LLM"), any(), any(), eq(pageable)))
                .thenReturn(dbPage);
        when(allocationRepository.findByShipmentIdInOrderByCreatedAtAsc(List.of(shipmentId)))
                .thenReturn(List.of());

        Page<ShipmentExpenseItemResponse> result = service.getLalamoveShipments(
                " DELIVERED ", " SELLER_TO_BUYER ", " unpaid ", " LLM ", null, null, pageable);

        assertEquals(1, result.getContent().size());
        assertEquals(7L, result.getTotalElements());
        assertEquals("UNPAID", result.getContent().get(0).paymentState());
        verify(shipmentRepository).searchLalamoveShipments(
                eq("DELIVERED"), eq("SELLER_TO_BUYER"), eq("UNPAID"), eq("LLM"), any(), any(), eq(pageable));
    }
}
