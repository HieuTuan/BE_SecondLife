package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.FundReconciliationUpdateRequest;
import com.secondlife.secondlife.dto.request.FundSourceAssignAccountRequest;
import com.secondlife.secondlife.dto.request.FundSourceStatusUpdateRequest;
import com.secondlife.secondlife.dto.request.PlatformFundSourceAccountRequest;
import com.secondlife.secondlife.dto.response.FundFlowSummaryResponse;
import com.secondlife.secondlife.dto.response.FundSourceTransactionResponse;
import com.secondlife.secondlife.dto.response.PlatformFundSourceAccountResponse;
import com.secondlife.secondlife.dto.response.StaffFundSourceOptionResponse;
import com.secondlife.secondlife.dto.response.TransactionFlowTraceResponse;
import com.secondlife.secondlife.entity.DepositRequest;
import com.secondlife.secondlife.entity.FundSourceTransaction;
import com.secondlife.secondlife.entity.FundSourceTransactionHistory;
import com.secondlife.secondlife.entity.LalamovePayment;
import com.secondlife.secondlife.entity.LalamovePaymentAllocation;
import com.secondlife.secondlife.entity.Order;
import com.secondlife.secondlife.entity.OrderSettlement;
import com.secondlife.secondlife.entity.PlatformFundSourceAccount;
import com.secondlife.secondlife.entity.PlatformFundSourceAccountAudit;
import com.secondlife.secondlife.entity.Shipment;
import com.secondlife.secondlife.entity.SystemWallet;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.entity.UserWallet;
import com.secondlife.secondlife.entity.WalletTransaction;
import com.secondlife.secondlife.entity.WalletWithdrawal;
import com.secondlife.secondlife.enums.DepositStatus;
import com.secondlife.secondlife.enums.FinancialTraceLayer;
import com.secondlife.secondlife.enums.FundFlowDirection;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.FundSourceAccountStatus;
import com.secondlife.secondlife.enums.FundSourceAccountType;
import com.secondlife.secondlife.enums.FundSourcePurpose;
import com.secondlife.secondlife.enums.FundSourceTransactionType;
import com.secondlife.secondlife.enums.FundTransactionStatus;
import com.secondlife.secondlife.enums.FundTransferStatus;
import com.secondlife.secondlife.enums.LalamovePaymentModel;
import com.secondlife.secondlife.enums.OrderPaymentMethod;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.enums.WalletTransactionReferenceType;
import com.secondlife.secondlife.enums.WalletTransactionType;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.mapper.FundSourceMapper;
import com.secondlife.secondlife.repository.DepositRequestRepository;
import com.secondlife.secondlife.repository.FundSourceTransactionHistoryRepository;
import com.secondlife.secondlife.repository.FundSourceTransactionRepository;
import com.secondlife.secondlife.repository.LalamovePaymentAllocationRepository;
import com.secondlife.secondlife.repository.LalamovePaymentRepository;
import com.secondlife.secondlife.repository.OrderCommissionSnapshotRepository;
import com.secondlife.secondlife.repository.OrderRepository;
import com.secondlife.secondlife.repository.OrderSettlementRepository;
import com.secondlife.secondlife.repository.PlatformFundSourceAccountAuditRepository;
import com.secondlife.secondlife.repository.PlatformFundSourceAccountRepository;
import com.secondlife.secondlife.repository.ReturnShippingFeeRepository;
import com.secondlife.secondlife.repository.SePayTransferReceiptRepository;
import com.secondlife.secondlife.repository.ShipmentRepository;
import com.secondlife.secondlife.repository.SystemWalletRepository;
import com.secondlife.secondlife.repository.SystemWalletTransactionRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.repository.UserWalletRepository;
import com.secondlife.secondlife.repository.WalletTransactionRepository;
import com.secondlife.secondlife.repository.WalletWithdrawalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FundSourceServiceImplTest {

    @Mock
    private PlatformFundSourceAccountRepository accountRepository;
    @Mock
    private PlatformFundSourceAccountAuditRepository auditRepository;
    @Mock
    private FundSourceTransactionRepository transactionRepository;
    @Mock
    private FundSourceTransactionHistoryRepository historyRepository;
    @Mock
    private SePayTransferReceiptRepository sePayTransferReceiptRepository;
    @Mock
    private UserWalletRepository userWalletRepository;
    @Mock
    private SystemWalletRepository systemWalletRepository;
    @Mock
    private WalletWithdrawalRepository walletWithdrawalRepository;
    @Mock
    private WalletTransactionRepository walletTransactionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private DepositRequestRepository depositRequestRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private SystemWalletTransactionRepository systemWalletTransactionRepository;
    @Mock
    private ShipmentRepository shipmentRepository;
    @Mock
    private LalamovePaymentRepository lalamovePaymentRepository;
    @Mock
    private LalamovePaymentAllocationRepository lalamovePaymentAllocationRepository;
    @Mock
    private OrderCommissionSnapshotRepository orderCommissionSnapshotRepository;
    @Mock
    private OrderSettlementRepository orderSettlementRepository;
    @Mock
    private ReturnShippingFeeRepository returnShippingFeeRepository;

    private FundSourceServiceImpl service;

    private UUID adminId;
    private UUID staffId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        service = new FundSourceServiceImpl(
                accountRepository,
                auditRepository,
                transactionRepository,
                historyRepository,
                sePayTransferReceiptRepository,
                userWalletRepository,
                systemWalletRepository,
                walletWithdrawalRepository,
                walletTransactionRepository,
                userRepository,
                depositRequestRepository,
                orderRepository,
                systemWalletTransactionRepository,
                shipmentRepository,
                lalamovePaymentRepository,
                lalamovePaymentAllocationRepository,
                orderCommissionSnapshotRepository,
                orderSettlementRepository,
                returnShippingFeeRepository,
                new FundSourceMapper(Mappers.getMapper(FundSourceMapper.Delegate.class))
        );
        adminId = UUID.randomUUID();
        staffId = UUID.randomUUID();
        userId = UUID.randomUUID();
    }

    @Test
    void createFundSourceAccount_masksAccountNumberInAuditAndPersistsActive() {
        PlatformFundSourceAccountRequest request = new PlatformFundSourceAccountRequest(
                "sl-src-vcb-out-01",
                "vcb",
                "Vietcombank",
                "Cong Ty SecondLife",
                "01234567899876",
                FundSourceAccountType.PAYOUT,
                FundSourcePurpose.OUTFLOW_ONLY,
                true,
                "Tài khoản chi trả rút tiền chính",
                "Khởi tạo tài khoản chi trả"
        );
        when(accountRepository.existsByInternalCodeIgnoreCase("SL-SRC-VCB-OUT-01")).thenReturn(false);
        when(accountRepository.save(any(PlatformFundSourceAccount.class))).thenAnswer(inv -> {
            PlatformFundSourceAccount acc = inv.getArgument(0);
            acc.setId(UUID.randomUUID());
            return acc;
        });

        PlatformFundSourceAccountResponse response = service.createFundSourceAccount(request, adminId);

        assertEquals("SL-SRC-VCB-OUT-01", response.internalCode());
        assertEquals("****9876", response.accountNumberMasked());
        assertEquals(FundSourceAccountStatus.ACTIVE, response.status());
        assertTrue(response.allowStaffWithdrawal());

        ArgumentCaptor<PlatformFundSourceAccountAudit> auditCaptor =
                ArgumentCaptor.forClass(PlatformFundSourceAccountAudit.class);
        verify(auditRepository).save(auditCaptor.capture());
        assertEquals("CREATE", auditCaptor.getValue().getAction());
        assertFalse(auditCaptor.getValue().getChangeSummary().contains("01234567899876"));
        assertTrue(auditCaptor.getValue().getChangeSummary().contains("****9876"));
    }

    @Test
    void createFundSourceAccount_rejectsStaffWithdrawalWhenPurposeIsInflowOnly() {
        PlatformFundSourceAccountRequest request = new PlatformFundSourceAccountRequest(
                "SL-SRC-IN-01",
                "MB",
                "MB Bank",
                "CONG TY SECONDLIFE",
                "999988887777",
                FundSourceAccountType.RECEIVING,
                FundSourcePurpose.INFLOW_ONLY,
                true,
                null,
                null
        );

        assertThrows(BadRequestException.class, () -> service.createFundSourceAccount(request, adminId));
        verify(accountRepository, never()).save(any());
    }

    @Test
    void updateFundSourceStatus_requiresReasonForDeactivateAndRecordsAudit() {
        PlatformFundSourceAccount account = buildActivePayoutAccount();
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));

        assertThrows(BadRequestException.class, () -> service.updateFundSourceStatus(
                account.getId(),
                new FundSourceStatusUpdateRequest(FundSourceAccountStatus.INACTIVE, "  "),
                adminId));

        when(accountRepository.save(any(PlatformFundSourceAccount.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactionRepository.aggregateBySourceAccount(
                FundTransactionStatus.CANCELLED, FundReconciliationStatus.REVERSED)).thenReturn(List.of());

        PlatformFundSourceAccountResponse updated = service.updateFundSourceStatus(
                account.getId(),
                new FundSourceStatusUpdateRequest(FundSourceAccountStatus.INACTIVE, "Bảo trì tài khoản ngân hàng"),
                adminId);

        assertEquals(FundSourceAccountStatus.INACTIVE, updated.status());
        ArgumentCaptor<PlatformFundSourceAccountAudit> captor =
                ArgumentCaptor.forClass(PlatformFundSourceAccountAudit.class);
        verify(auditRepository).save(captor.capture());
        assertEquals("DEACTIVATE", captor.getValue().getAction());
        assertEquals(FundSourceAccountStatus.ACTIVE, captor.getValue().getOldStatus());
        assertEquals(FundSourceAccountStatus.INACTIVE, captor.getValue().getNewStatus());
    }

    @Test
    void getActiveStaffWithdrawalSources_returnsMaskedOptionsOnly() {
        PlatformFundSourceAccount account = buildActivePayoutAccount();
        when(accountRepository.findByStatusAndAllowStaffWithdrawalTrueOrderByInternalCodeAsc(
                FundSourceAccountStatus.ACTIVE)).thenReturn(List.of(account));

        List<StaffFundSourceOptionResponse> options = service.getActiveStaffWithdrawalSources();

        assertEquals(1, options.size());
        assertEquals("****9876", options.get(0).accountNumberMasked());
        assertEquals(account.getInternalCode(), options.get(0).internalCode());
    }

    @Test
    void recordWithdrawalTransfer_activeSource_createsPendingReconciliationAndNeverTouchesWallets() {
        PlatformFundSourceAccount account = buildActivePayoutAccount();
        WalletWithdrawal withdrawal = buildTransferredWithdrawal();
        Instant originalDeadline = withdrawal.getDisputeDeadline();

        WalletTransaction walletTx = new WalletTransaction();
        walletTx.setId(UUID.randomUUID());

        when(transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawal.getId(), FundTransactionStatus.CANCELLED)).thenReturn(Optional.empty());
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(transactionRepository.existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNot(
                account.getId(), "FT2400012345", FundTransactionStatus.CANCELLED)).thenReturn(false);
        when(walletTransactionRepository.findFirstByReferenceTypeAndReferenceIdAndTypeOrderByCreatedAtAsc(
                WalletTransactionReferenceType.WITHDRAWAL, withdrawal.getId(), WalletTransactionType.WITHDRAW))
                .thenReturn(Optional.of(walletTx));
        when(transactionRepository.save(any(FundSourceTransaction.class))).thenAnswer(inv -> {
            FundSourceTransaction tx = inv.getArgument(0);
            tx.setId(UUID.randomUUID());
            return tx;
        });

        FundSourceTransactionResponse result = service.recordWithdrawalTransfer(
                withdrawal, account.getId(), "FT2400012345", staffId);

        assertEquals(FundFlowDirection.OUTFLOW, result.direction());
        assertEquals(FundSourceTransactionType.USER_WITHDRAWAL, result.transactionType());
        assertEquals(FundReconciliationStatus.PENDING_RECONCILIATION, result.reconciliationStatus());
        assertEquals(account.getId(), result.sourceAccountId());
        assertEquals("****9876", result.sourceAccountNumberMasked());
        assertEquals(walletTx.getId(), result.walletTransactionId());
        assertEquals(originalDeadline, withdrawal.getDisputeDeadline());

        verify(historyRepository).save(any(FundSourceTransactionHistory.class));
        verifyNoInteractions(userWalletRepository);
    }

    @Test
    void recordWithdrawalTransfer_rejectsInactiveOrDisallowedOrMissingSource() {
        WalletWithdrawal withdrawal = buildTransferredWithdrawal();
        when(transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawal.getId(), FundTransactionStatus.CANCELLED)).thenReturn(Optional.empty());

        PlatformFundSourceAccount inactive = buildActivePayoutAccount();
        inactive.setStatus(FundSourceAccountStatus.INACTIVE);
        when(accountRepository.findById(inactive.getId())).thenReturn(Optional.of(inactive));
        assertThrows(BadRequestException.class, () ->
                service.recordWithdrawalTransfer(withdrawal, inactive.getId(), null, staffId));

        PlatformFundSourceAccount notAllowed = buildActivePayoutAccount();
        notAllowed.setAllowStaffWithdrawal(false);
        when(accountRepository.findById(notAllowed.getId())).thenReturn(Optional.of(notAllowed));
        assertThrows(BadRequestException.class, () ->
                service.recordWithdrawalTransfer(withdrawal, notAllowed.getId(), null, staffId));

        UUID unknownId = UUID.randomUUID();
        when(accountRepository.findById(unknownId)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () ->
                service.recordWithdrawalTransfer(withdrawal, unknownId, null, staffId));

        when(accountRepository.countByStatusAndAllowStaffWithdrawalTrue(FundSourceAccountStatus.ACTIVE)).thenReturn(1L);
        assertThrows(BadRequestException.class, () ->
                service.recordWithdrawalTransfer(withdrawal, null, null, staffId));
    }

    @Test
    void recordWithdrawalTransfer_whenNoActiveSourceConfigured_recordsNotRecordedHonestly() {
        WalletWithdrawal withdrawal = buildTransferredWithdrawal();
        when(transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawal.getId(), FundTransactionStatus.CANCELLED)).thenReturn(Optional.empty());
        when(accountRepository.countByStatusAndAllowStaffWithdrawalTrue(FundSourceAccountStatus.ACTIVE)).thenReturn(0L);
        when(walletTransactionRepository.findFirstByReferenceTypeAndReferenceIdAndTypeOrderByCreatedAtAsc(
                any(), any(), any())).thenReturn(Optional.empty());
        when(transactionRepository.save(any(FundSourceTransaction.class))).thenAnswer(inv -> {
            FundSourceTransaction tx = inv.getArgument(0);
            tx.setId(UUID.randomUUID());
            return tx;
        });

        FundSourceTransactionResponse result = service.recordWithdrawalTransfer(withdrawal, null, null, staffId);

        assertNull(result.sourceAccountId());
        assertEquals("NOT_RECORDED", result.sourceAccountCode());
        assertEquals(FundReconciliationStatus.NOT_RECORDED, result.reconciliationStatus());
    }

    @Test
    void recordWithdrawalTransfer_idempotentAntiDuplicatePerWithdrawalId() {
        WalletWithdrawal withdrawal = buildTransferredWithdrawal();
        FundSourceTransaction existing = new FundSourceTransaction();
        existing.setId(UUID.randomUUID());
        existing.setWithdrawalId(withdrawal.getId());
        existing.setAmount(withdrawal.getAmount());
        existing.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);

        when(transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawal.getId(), FundTransactionStatus.CANCELLED)).thenReturn(Optional.of(existing));

        FundSourceTransactionResponse result = service.recordWithdrawalTransfer(
                withdrawal, UUID.randomUUID(), "FT-DUP", staffId);

        assertEquals(existing.getId(), result.id());
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void recordWithdrawalTransfer_rejectsDuplicateExternalBankReferenceOnSameSource() {
        PlatformFundSourceAccount account = buildActivePayoutAccount();
        WalletWithdrawal withdrawal = buildTransferredWithdrawal();

        when(transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawal.getId(), FundTransactionStatus.CANCELLED)).thenReturn(Optional.empty());
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(transactionRepository.existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNot(
                account.getId(), "FT-9999", FundTransactionStatus.CANCELLED)).thenReturn(true);

        assertThrows(ConflictException.class, () ->
                service.recordWithdrawalTransfer(withdrawal, account.getId(), "FT-9999", staffId));
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void updateReconciliationStatus_blocksReconciledWhenSourceIsNotRecorded() {
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setSourceAccountId(null);
        tx.setAmount(new BigDecimal("250000.00"));
        tx.setReconciliationStatus(FundReconciliationStatus.NOT_RECORDED);
        when(transactionRepository.findByIdForUpdate(tx.getId())).thenReturn(Optional.of(tx));

        assertThrows(BadRequestException.class, () -> service.updateReconciliationStatus(
                tx.getId(),
                new FundReconciliationUpdateRequest(FundReconciliationStatus.RECONCILED, "Khớp sao kê", null, null),
                adminId));
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void updateReconciliationStatus_validTransitionsRecordImmutableHistoryAndPreserveAmountAnd48hWindow() {
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setSourceAccountId(UUID.randomUUID());
        tx.setAmount(new BigDecimal("500000.00"));
        tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        tx.setTransferStatus(FundTransferStatus.RECORDED);

        when(transactionRepository.findByIdForUpdate(tx.getId())).thenReturn(Optional.of(tx));
        when(transactionRepository.save(any(FundSourceTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId())).thenReturn(List.of());

        // MISMATCH requires reason >= 5 chars
        assertThrows(BadRequestException.class, () -> service.updateReconciliationStatus(
                tx.getId(),
                new FundReconciliationUpdateRequest(FundReconciliationStatus.MISMATCH, "sai", null, null),
                adminId));

        // PENDING_RECONCILIATION -> RECONCILED
        FundSourceTransactionResponse reconciled = service.updateReconciliationStatus(
                tx.getId(),
                new FundReconciliationUpdateRequest(FundReconciliationStatus.RECONCILED, null, "Đã khớp sao kê VCB", null),
                adminId);

        assertEquals(FundReconciliationStatus.RECONCILED, reconciled.reconciliationStatus());
        assertEquals(adminId, reconciled.reconciledBy());
        assertNotNull(reconciled.reconciledAt());
        assertEquals(new BigDecimal("500000.00"), reconciled.amount());

        // RECONCILED -> MISMATCH
        FundSourceTransactionResponse mismatch = service.updateReconciliationStatus(
                tx.getId(),
                new FundReconciliationUpdateRequest(FundReconciliationStatus.MISMATCH, "Phát hiện sai mã tham chiếu", null, null),
                adminId);
        assertEquals(FundReconciliationStatus.MISMATCH, mismatch.reconciliationStatus());

        // MISMATCH -> REVERSED
        FundSourceTransactionResponse reversed = service.updateReconciliationStatus(
                tx.getId(),
                new FundReconciliationUpdateRequest(FundReconciliationStatus.REVERSED, "Ngân hàng hoàn trả lệnh chuyển", null, null),
                adminId);
        assertEquals(FundReconciliationStatus.REVERSED, reversed.reconciliationStatus());
        assertEquals(FundTransferStatus.REVERSED, reversed.transferStatus());

        // Never touches WalletWithdrawal or UserWallet!
        verifyNoInteractions(walletWithdrawalRepository);
        verifyNoInteractions(userWalletRepository);
    }

    @Test
    void markWithdrawalRefundedToWallet_movesToUnderReviewWithoutAlteringAmount() {
        UUID withdrawalId = UUID.randomUUID();
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setWithdrawalId(withdrawalId);
        tx.setAmount(new BigDecimal("300000.00"));
        tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);

        when(transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawalId, FundTransactionStatus.CANCELLED)).thenReturn(Optional.of(tx));

        service.markWithdrawalRefundedToWallet(withdrawalId, staffId, "Hoàn tiền về ví do sai STK");

        assertEquals(FundReconciliationStatus.UNDER_REVIEW, tx.getReconciliationStatus());
        assertEquals(new BigDecimal("300000.00"), tx.getAmount());
        verify(transactionRepository).save(tx);
        verify(historyRepository).save(any(FundSourceTransactionHistory.class));
    }

    @Test
    void getFundFlowSummary_separatesInflowOutflowLiabilitiesWithoutDoubleCounting() {
        when(sePayTransferReceiptRepository.sumAmountInRange(any(), any())).thenReturn(new BigDecimal("10000000"));
        when(transactionRepository.sumAmountByDirectionInRange(
                eq(FundFlowDirection.INFLOW), eq(FundTransactionStatus.CANCELLED),
                eq(FundReconciliationStatus.REVERSED), any(), any()))
                .thenReturn(new BigDecimal("10500000"));
        when(transactionRepository.sumAmountByDirectionAndTypeInRange(
                eq(FundFlowDirection.INFLOW), eq(FundSourceTransactionType.USER_DEPOSIT),
                eq(FundTransactionStatus.CANCELLED), eq(FundReconciliationStatus.REVERSED), any(), any()))
                .thenReturn(new BigDecimal("4000000"));
        when(transactionRepository.sumAmountByDirectionAndTypeInRange(
                eq(FundFlowDirection.INFLOW), eq(FundSourceTransactionType.ORDER_BANK_PAYMENT),
                eq(FundTransactionStatus.CANCELLED), eq(FundReconciliationStatus.REVERSED), any(), any()))
                .thenReturn(new BigDecimal("6500000"));
        when(transactionRepository.sumAmountByDirectionInRange(
                eq(FundFlowDirection.OUTFLOW), eq(FundTransactionStatus.CANCELLED),
                eq(FundReconciliationStatus.REVERSED), any(), any()))
                .thenReturn(new BigDecimal("3500000"));
        when(transactionRepository.sumAmountByDirectionAndTypeInRange(
                eq(FundFlowDirection.OUTFLOW), eq(FundSourceTransactionType.USER_WITHDRAWAL),
                eq(FundTransactionStatus.CANCELLED), eq(FundReconciliationStatus.REVERSED), any(), any()))
                .thenReturn(new BigDecimal("3000000"));
        when(transactionRepository.sumAmountByTypesInRange(
                eq(FundFlowDirection.OUTFLOW),
                eq(List.of(FundSourceTransactionType.LALAMOVE_PAYMENT, FundSourceTransactionType.LALAMOVE_TOPUP)),
                eq(FundTransactionStatus.CANCELLED), eq(FundReconciliationStatus.REVERSED), any(), any()))
                .thenReturn(new BigDecimal("500000"));
        when(walletWithdrawalRepository.sumPendingLiability()).thenReturn(new BigDecimal("700000"));
        when(userWalletRepository.sumAvailableBalance()).thenReturn(new BigDecimal("4500000"));
        when(userWalletRepository.sumReservedBalance()).thenReturn(new BigDecimal("700000"));
        when(returnShippingFeeRepository.sumAllOutstandingDebt()).thenReturn(new BigDecimal("120000"));
        when(systemWalletTransactionRepository.sumTotalUnfundedExpense()).thenReturn(new BigDecimal("45000"));

        SystemWallet sys = new SystemWallet();
        sys.setId(SystemWallet.MAIN);
        sys.setHeldBalance(new BigDecimal("2000000"));
        sys.setShippingBalance(new BigDecimal("150000"));
        sys.setRevenueBalance(new BigDecimal("350000"));
        when(systemWalletRepository.findById(SystemWallet.MAIN)).thenReturn(Optional.of(sys));

        when(transactionRepository.countByReconciliationStatusInRange(
                eq(FundReconciliationStatus.PENDING_RECONCILIATION), eq(FundTransactionStatus.CANCELLED), any(), any()))
                .thenReturn(4L);
        when(transactionRepository.countByReconciliationStatusInRange(
                eq(FundReconciliationStatus.NOT_RECORDED), eq(FundTransactionStatus.CANCELLED), any(), any()))
                .thenReturn(2L);
        when(transactionRepository.countByReconciliationStatusInRange(
                eq(FundReconciliationStatus.RECONCILED), eq(FundTransactionStatus.CANCELLED), any(), any()))
                .thenReturn(10L);
        when(transactionRepository.countByReconciliationStatusInRange(
                eq(FundReconciliationStatus.MISMATCH), eq(FundTransactionStatus.CANCELLED), any(), any()))
                .thenReturn(1L);
        when(transactionRepository.countByReconciliationStatusInRange(
                eq(FundReconciliationStatus.UNDER_REVIEW), eq(FundTransactionStatus.CANCELLED), any(), any()))
                .thenReturn(1L);
        when(transactionRepository.countByReconciliationStatusInRange(
                eq(FundReconciliationStatus.REVERSED), eq(FundTransactionStatus.CANCELLED), any(), any()))
                .thenReturn(0L);
        when(transactionRepository.countByDirectionInRange(
                eq(FundFlowDirection.OUTFLOW), eq(FundTransactionStatus.CANCELLED),
                eq(FundReconciliationStatus.REVERSED), any(), any()))
                .thenReturn(18L);

        FundFlowSummaryResponse summary = service.getFundFlowSummary(null, null);

        // Must NOT double-count sepayDepositInflow on top of FundSourceTransaction INFLOW sum
        assertEquals(new BigDecimal("10500000.00"), summary.actualBankInflow());
        assertEquals(new BigDecimal("10000000.00"), summary.sepayDepositInflow());
        assertEquals(new BigDecimal("3500000.00"), summary.actualBankOutflow());
        assertEquals(new BigDecimal("7000000.00"), summary.netBankFlow());
        assertEquals(new BigDecimal("3000000.00"), summary.withdrawalOutflowTotal());
        assertEquals(new BigDecimal("3000000.00"), summary.withdrawalOutflow());
        assertEquals(new BigDecimal("500000.00"), summary.lalamoveOutflow());
        assertEquals(new BigDecimal("4000000.00"), summary.userDepositInflow());
        assertEquals(new BigDecimal("6500000.00"), summary.orderBankPaymentInflow());
        assertEquals(new BigDecimal("120000.00"), summary.totalSellerReturnShippingDebt());
        assertEquals(new BigDecimal("45000.00"), summary.totalUnfundedExpense());
        assertEquals(new BigDecimal("700000.00"), summary.pendingWithdrawalLiability());
        assertEquals(new BigDecimal("4500000.00"), summary.userWalletAvailableTotal());
        assertEquals(new BigDecimal("700000.00"), summary.userWalletReservedTotal());
        assertEquals(new BigDecimal("2000000.00"), summary.systemWalletHeldBalance());
        assertEquals(new BigDecimal("150000.00"), summary.systemWalletShippingBalance());
        assertEquals(new BigDecimal("350000.00"), summary.systemWalletRevenueBalance());
        assertEquals(4L, summary.pendingReconciliationCount());
        assertEquals(2L, summary.notRecordedSourceCount());
        assertEquals(10L, summary.reconciledCount());
        assertEquals(1L, summary.mismatchCount());
        assertEquals(18L, summary.totalRecordedOutflowTransactions());
        assertFalse(summary.realTimeBankBalanceSupported());
    }

    @Test
    void recordSePayInflow_isIdempotentAndMatchesActiveReceivingAccount() {
        PlatformFundSourceAccount receiving = new PlatformFundSourceAccount();
        receiving.setId(UUID.randomUUID());
        receiving.setInternalCode("SL-SRC-MB-IN-01");
        receiving.setBankCode("MB");
        receiving.setBankName("MB Bank");
        receiving.setAccountHolderName("CONG TY SECONDLIFE");
        receiving.setAccountNumber("099988887777");
        receiving.setStatus(FundSourceAccountStatus.ACTIVE);

        UUID depositId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Instant occurred = Instant.parse("2026-11-30T10:00:00Z");

        when(transactionRepository.findBySepayTransactionIdAndTransactionStatusNot(991001L, FundTransactionStatus.CANCELLED))
                .thenReturn(Optional.empty());
        when(accountRepository.findFirstByAccountNumberAndStatusOrderByCreatedAtAsc("099988887777", FundSourceAccountStatus.ACTIVE))
                .thenReturn(Optional.of(receiving));
        when(transactionRepository.save(any(FundSourceTransaction.class))).thenAnswer(inv -> {
            FundSourceTransaction tx = inv.getArgument(0);
            tx.setId(UUID.randomUUID());
            return tx;
        });

        FundSourceTransactionResponse res = service.recordSePayInflow(
                991001L, "SCL123456", new BigDecimal("1500000"), "099988887777",
                "FT-SEPAY-1", occurred, depositId, orderId, userId, "Nguyen Van A", "BUYER");

        assertEquals(FundFlowDirection.INFLOW, res.direction());
        assertEquals(FundSourceTransactionType.ORDER_BANK_PAYMENT, res.transactionType());
        assertEquals(receiving.getId(), res.sourceAccountId());
        assertEquals("SL-SRC-MB-IN-01", res.sourceAccountCode());
        assertEquals(991001L, res.sepayTransactionId());
        assertEquals(orderId, res.orderId());
        assertEquals(occurred, res.occurredAt());
        verify(historyRepository).save(any(FundSourceTransactionHistory.class));
    }

    @Test
    void getTransactionTrace_withdrawalIncludesPooledBalanceProvenanceNotice() {
        WalletWithdrawal withdrawal = buildTransferredWithdrawal();
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setTransactionCode("SLFT-20261201-ABCDEF12");
        tx.setDirection(FundFlowDirection.OUTFLOW);
        tx.setTransactionType(FundSourceTransactionType.USER_WITHDRAWAL);
        tx.setWithdrawalId(withdrawal.getId());
        tx.setAmount(new BigDecimal("500000.00"));
        tx.setCurrency("VND");
        tx.setOccurredAt(Instant.now());
        tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);

        when(transactionRepository.findById(tx.getId())).thenReturn(Optional.of(tx));
        when(walletWithdrawalRepository.findById(withdrawal.getId())).thenReturn(Optional.of(withdrawal));
        when(walletTransactionRepository.findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(
                WalletTransactionReferenceType.WITHDRAWAL, withdrawal.getId())).thenReturn(List.of());
        when(historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId())).thenReturn(List.of());

        TransactionFlowTraceResponse trace = service.getTransactionTrace(tx.getId());

        assertEquals("WITHDRAWAL", trace.traceScope());
        assertNotNull(trace.provenanceNotice());
        assertTrue(trace.provenanceNotice().contains("pooled wallet balance"));
        assertTrue(trace.events().stream().anyMatch(e -> e.layer() == FinancialTraceLayer.ACTUAL_BANK_OUTFLOW));
    }

    @Test
    void getOrderFinancialTrace_combinesInflowAndSettlementRevenue() {
        UUID orderId = UUID.randomUUID();
        User buyer = new User();
        buyer.setId(UUID.randomUUID());
        buyer.setEmail("buyer@secondlife.vn");
        User seller = new User();
        seller.setId(UUID.randomUUID());
        seller.setEmail("seller@secondlife.vn");

        Order order = new Order();
        order.setId(orderId);
        order.setBuyer(buyer);
        order.setSeller(seller);
        order.setPaymentMethod(OrderPaymentMethod.BANK_TRANSFER);
        order.setStatus(OrderStatus.COMPLETED);
        order.setFinalPrice(new BigDecimal("1000000.00"));
        order.setShippingFee(new BigDecimal("35000.00"));
        order.setCreatedAt(Instant.parse("2026-11-29T08:00:00Z"));

        FundSourceTransaction inflowTx = new FundSourceTransaction();
        inflowTx.setId(UUID.randomUUID());
        inflowTx.setTransactionCode("SLFT-IN-01");
        inflowTx.setDirection(FundFlowDirection.INFLOW);
        inflowTx.setTransactionType(FundSourceTransactionType.ORDER_BANK_PAYMENT);
        inflowTx.setOrderId(orderId);
        inflowTx.setAmount(new BigDecimal("1035000.00"));
        inflowTx.setCurrency("VND");
        inflowTx.setOccurredAt(Instant.parse("2026-11-29T08:05:00Z"));
        inflowTx.setTransactionStatus(FundTransactionStatus.RECORDED);
        inflowTx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);

        OrderSettlement settlement = new OrderSettlement();
        settlement.setId(UUID.randomUUID());
        settlement.setOrderId(orderId);
        settlement.setSellerId(seller.getId());
        settlement.setPlatformCommission(new BigDecimal("50000.00"));
        settlement.setSellerPayout(new BigDecimal("950000.00"));
        settlement.setCurrency("VND");
        settlement.setSettledAt(Instant.parse("2026-11-30T10:00:00Z"));

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(depositRequestRepository.findByOrderId(orderId)).thenReturn(Optional.empty());
        when(transactionRepository.findByOrderIdOrderByOccurredAtAsc(orderId)).thenReturn(List.of(inflowTx));
        when(walletTransactionRepository.findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(
                WalletTransactionReferenceType.ORDER, orderId)).thenReturn(List.of());
        when(systemWalletTransactionRepository.findByOrderIdOrderByCreatedAtAsc(orderId)).thenReturn(List.of());
        when(shipmentRepository.findByOrderIdOrderByCreatedAtAsc(orderId)).thenReturn(List.of());
        when(orderCommissionSnapshotRepository.findByOrderId(orderId)).thenReturn(Optional.empty());
        when(orderSettlementRepository.findByOrderId(orderId)).thenReturn(Optional.of(settlement));
        when(userRepository.findAllById(any())).thenReturn(List.of(buyer, seller));

        TransactionFlowTraceResponse trace = service.getOrderFinancialTrace(orderId);

        assertEquals("ORDER", trace.traceScope());
        assertEquals(new BigDecimal("1035000.00"), trace.totalActualBankInflow());
        assertEquals(new BigDecimal("50000.00"), trace.platformRevenueRecognized());
        assertTrue(trace.events().stream().anyMatch(e -> e.layer() == FinancialTraceLayer.ACTUAL_BANK_INFLOW));
        assertTrue(trace.events().stream().anyMatch(e -> e.layer() == FinancialTraceLayer.REVENUE_RECOGNITION));
    }

    @Test
    void cancelWithdrawalTransferForRetry_marksCancelledAndReversedWithHistory() {
        UUID withdrawalId = UUID.randomUUID();
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setWithdrawalId(withdrawalId);
        tx.setTransactionStatus(FundTransactionStatus.RECORDED);
        tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        tx.setTransferStatus(FundTransferStatus.RECORDED);

        when(transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawalId, FundTransactionStatus.CANCELLED)).thenReturn(Optional.of(tx));

        service.cancelWithdrawalTransferForRetry(withdrawalId, staffId, "Chuyển khoản lại do sai nội dung");

        assertEquals(FundTransactionStatus.CANCELLED, tx.getTransactionStatus());
        assertEquals(FundReconciliationStatus.REVERSED, tx.getReconciliationStatus());
        assertEquals(FundTransferStatus.REVERSED, tx.getTransferStatus());
        verify(transactionRepository).save(tx);
        verify(historyRepository).save(any(FundSourceTransactionHistory.class));
    }

    @Test
    void cancelLalamoveOutflow_marksCancelledAndReversedWithHistory() {
        UUID paymentId = UUID.randomUUID();
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setLalamovePaymentId(paymentId);
        tx.setTransactionStatus(FundTransactionStatus.RECORDED);
        tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        tx.setTransferStatus(FundTransferStatus.RECORDED);

        when(transactionRepository.findByLalamovePaymentIdAndTransactionStatusNot(
                paymentId, FundTransactionStatus.CANCELLED)).thenReturn(Optional.of(tx));

        service.cancelLalamoveOutflow(paymentId, adminId, "Nhập nhầm chứng từ Lalamove");

        assertEquals(FundTransactionStatus.CANCELLED, tx.getTransactionStatus());
        assertEquals(FundReconciliationStatus.REVERSED, tx.getReconciliationStatus());
        assertEquals(FundTransferStatus.REVERSED, tx.getTransferStatus());
        verify(transactionRepository).save(tx);
        verify(historyRepository).save(any(FundSourceTransactionHistory.class));
    }

    @Test
    void updateReconciliationStatus_syncsLalamovePaymentWhenLinked() {
        UUID lalamovePaymentId = UUID.randomUUID();
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setSourceAccountId(UUID.randomUUID());
        tx.setLalamovePaymentId(lalamovePaymentId);
        tx.setAmount(new BigDecimal("150000.00"));
        tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        tx.setTransferStatus(FundTransferStatus.RECORDED);

        LalamovePayment lp = new LalamovePayment();
        lp.setId(lalamovePaymentId);
        lp.setStatus("RECORDED");
        lp.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);

        when(transactionRepository.findByIdForUpdate(tx.getId())).thenReturn(Optional.of(tx));
        when(transactionRepository.save(any(FundSourceTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(lalamovePaymentRepository.findByIdForUpdate(lalamovePaymentId)).thenReturn(Optional.of(lp));
        when(historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId())).thenReturn(List.of());

        service.updateReconciliationStatus(
                tx.getId(),
                new FundReconciliationUpdateRequest(FundReconciliationStatus.REVERSED, "Ngân hàng hoàn trả", null, null),
                adminId);

        assertEquals(FundReconciliationStatus.REVERSED, lp.getReconciliationStatus());
        assertEquals("REVERSED", lp.getStatus());
        verify(lalamovePaymentRepository).save(lp);
    }

    @Test
    void getOrderFinancialTrace_deduplicatesLalamoveOutflowSkipsReversedAndIncludesDepositWalletTx() {
        UUID orderId = UUID.randomUUID();
        UUID depositRequestId = UUID.randomUUID();
        UUID shipmentId = UUID.randomUUID();
        UUID lalamovePaymentId = UUID.randomUUID();
        UUID lalamoveFundTxId = UUID.randomUUID();

        User buyer = new User();
        buyer.setId(UUID.randomUUID());
        buyer.setEmail("buyer@secondlife.vn");
        User seller = new User();
        seller.setId(UUID.randomUUID());
        seller.setEmail("seller@secondlife.vn");

        Order order = new Order();
        order.setId(orderId);
        order.setBuyer(buyer);
        order.setSeller(seller);
        order.setPaymentMethod(OrderPaymentMethod.BANK_TRANSFER);
        order.setStatus(OrderStatus.COMPLETED);
        order.setFinalPrice(new BigDecimal("1000000.00"));
        order.setShippingFee(new BigDecimal("35000.00"));
        order.setCreatedAt(Instant.parse("2026-11-29T08:00:00Z"));

        DepositRequest depositRequest = new DepositRequest();
        depositRequest.setId(depositRequestId);
        depositRequest.setCode("SCLORD01");
        depositRequest.setAmount(new BigDecimal("1035000.00"));
        depositRequest.setReceivedAmount(new BigDecimal("1050000.00"));
        depositRequest.setStatus(DepositStatus.COMPLETED);
        depositRequest.setCreatedAt(Instant.parse("2026-11-29T08:01:00Z"));

        FundSourceTransaction reversedTx = new FundSourceTransaction();
        reversedTx.setId(UUID.randomUUID());
        reversedTx.setDirection(FundFlowDirection.OUTFLOW);
        reversedTx.setTransactionType(FundSourceTransactionType.LALAMOVE_PAYMENT);
        reversedTx.setAmount(new BigDecimal("99000.00"));
        reversedTx.setTransactionStatus(FundTransactionStatus.RECORDED);
        reversedTx.setReconciliationStatus(FundReconciliationStatus.REVERSED);

        FundSourceTransaction lalamoveTx = new FundSourceTransaction();
        lalamoveTx.setId(lalamoveFundTxId);
        lalamoveTx.setTransactionCode("SLFT-LLM-01");
        lalamoveTx.setDirection(FundFlowDirection.OUTFLOW);
        lalamoveTx.setTransactionType(FundSourceTransactionType.LALAMOVE_PAYMENT);
        lalamoveTx.setOrderId(orderId);
        lalamoveTx.setShipmentId(shipmentId);
        lalamoveTx.setLalamovePaymentId(lalamovePaymentId);
        lalamoveTx.setAmount(new BigDecimal("35000.00"));
        lalamoveTx.setCurrency("VND");
        lalamoveTx.setOccurredAt(Instant.parse("2026-11-29T09:00:00Z"));
        lalamoveTx.setTransactionStatus(FundTransactionStatus.RECORDED);
        lalamoveTx.setReconciliationStatus(FundReconciliationStatus.RECONCILED);

        Shipment shipment = new Shipment();
        shipment.setId(shipmentId);
        shipment.setOrderId(orderId);
        shipment.setSellerId(seller.getId());
        shipment.setProvider("LALAMOVE");
        shipment.setLeg("SELLER_TO_BUYER");
        shipment.setStatus("DELIVERED");
        shipment.setActualFee(new BigDecimal("35000.00"));
        shipment.setCreatedAt(Instant.parse("2026-11-29T08:30:00Z"));

        LalamovePayment lp = new LalamovePayment();
        lp.setId(lalamovePaymentId);
        lp.setPaymentCode("SLLM-01");
        lp.setPaymentModel(LalamovePaymentModel.PER_TRIP);
        lp.setAmount(new BigDecimal("35000.00"));
        lp.setCurrency("VND");
        lp.setStatus("RECORDED");
        lp.setReconciliationStatus(FundReconciliationStatus.RECONCILED);
        lp.setFundSourceTransactionId(lalamoveFundTxId);
        lp.setPaymentDate(Instant.parse("2026-11-29T09:00:00Z"));

        LalamovePaymentAllocation alloc = new LalamovePaymentAllocation();
        alloc.setId(UUID.randomUUID());
        alloc.setLalamovePaymentId(lalamovePaymentId);
        alloc.setShipmentId(shipmentId);
        alloc.setOrderId(orderId);
        alloc.setAllocatedAmount(new BigDecimal("35000.00"));

        UserWallet buyerWallet = new UserWallet();
        buyerWallet.setUser(buyer);
        WalletTransaction excessCredit = new WalletTransaction();
        excessCredit.setId(UUID.randomUUID());
        excessCredit.setWallet(buyerWallet);
        excessCredit.setType(WalletTransactionType.DEPOSIT);
        excessCredit.setReferenceType(WalletTransactionReferenceType.DEPOSIT_REQUEST);
        excessCredit.setReferenceId(depositRequestId);
        excessCredit.setAmount(new BigDecimal("15000.00"));
        excessCredit.setBalanceBefore(BigDecimal.ZERO);
        excessCredit.setBalanceAfter(new BigDecimal("15000.00"));
        excessCredit.setCreatedAt(Instant.parse("2026-11-29T08:06:00Z"));

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(depositRequestRepository.findByOrderId(orderId)).thenReturn(Optional.of(depositRequest));
        when(transactionRepository.findByOrderIdOrderByOccurredAtAsc(orderId)).thenReturn(List.of(reversedTx, lalamoveTx));
        when(walletTransactionRepository.findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(
                WalletTransactionReferenceType.ORDER, orderId)).thenReturn(List.of());
        when(walletTransactionRepository.findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(
                WalletTransactionReferenceType.DEPOSIT_REQUEST, depositRequestId)).thenReturn(List.of(excessCredit));
        when(systemWalletTransactionRepository.findByOrderIdOrderByCreatedAtAsc(orderId)).thenReturn(List.of());
        when(shipmentRepository.findByOrderIdOrderByCreatedAtAsc(orderId)).thenReturn(List.of(shipment));
        when(transactionRepository.findByShipmentIdOrderByOccurredAtAsc(shipmentId)).thenReturn(List.of(lalamoveTx));
        when(lalamovePaymentAllocationRepository.findByShipmentIdInOrderByCreatedAtAsc(List.of(shipmentId)))
                .thenReturn(List.of(alloc));
        when(lalamovePaymentRepository.findAllById(any())).thenReturn(List.of(lp));
        when(orderCommissionSnapshotRepository.findByOrderId(orderId)).thenReturn(Optional.empty());
        when(orderSettlementRepository.findByOrderId(orderId)).thenReturn(Optional.empty());
        when(userRepository.findAllById(any())).thenReturn(List.of(buyer, seller));

        TransactionFlowTraceResponse trace = service.getOrderFinancialTrace(orderId);

        assertEquals(new BigDecimal("35000.00"), trace.totalActualBankOutflow());
        long outflowEventCount = trace.events().stream()
                .filter(e -> e.layer() == FinancialTraceLayer.ACTUAL_BANK_OUTFLOW)
                .count();
        assertEquals(1L, outflowEventCount);
        assertTrue(trace.events().stream().anyMatch(e ->
                e.layer() == FinancialTraceLayer.INTERNAL_WALLET_MOVEMENT
                        && e.referenceId().equals(excessCredit.getId())));
    }

    @Test
    void getTransactionTrace_withdrawalRefundWalletTxUsesInflowDirection() {
        WalletWithdrawal withdrawal = buildTransferredWithdrawal();
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setTransactionCode("SLFT-WD-REFUND");
        tx.setDirection(FundFlowDirection.OUTFLOW);
        tx.setTransactionType(FundSourceTransactionType.USER_WITHDRAWAL);
        tx.setWithdrawalId(withdrawal.getId());
        tx.setAmount(new BigDecimal("500000.00"));
        tx.setCurrency("VND");
        tx.setOccurredAt(Instant.now());
        tx.setReconciliationStatus(FundReconciliationStatus.UNDER_REVIEW);

        WalletTransaction withdrawTx = new WalletTransaction();
        withdrawTx.setId(UUID.randomUUID());
        withdrawTx.setType(WalletTransactionType.WITHDRAW);
        withdrawTx.setAmount(new BigDecimal("-500000.00"));
        withdrawTx.setBalanceBefore(new BigDecimal("1000000.00"));
        withdrawTx.setBalanceAfter(new BigDecimal("500000.00"));
        withdrawTx.setCreatedAt(Instant.now().minusSeconds(60));

        WalletTransaction refundTx = new WalletTransaction();
        refundTx.setId(UUID.randomUUID());
        refundTx.setType(WalletTransactionType.REFUND);
        refundTx.setAmount(new BigDecimal("500000.00"));
        refundTx.setBalanceBefore(new BigDecimal("500000.00"));
        refundTx.setBalanceAfter(new BigDecimal("1000000.00"));
        refundTx.setCreatedAt(Instant.now());

        when(transactionRepository.findById(tx.getId())).thenReturn(Optional.of(tx));
        when(walletWithdrawalRepository.findById(withdrawal.getId())).thenReturn(Optional.of(withdrawal));
        when(walletTransactionRepository.findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(
                WalletTransactionReferenceType.WITHDRAWAL, withdrawal.getId())).thenReturn(List.of(withdrawTx, refundTx));
        when(historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId())).thenReturn(List.of());

        TransactionFlowTraceResponse trace = service.getTransactionTrace(tx.getId());

        assertTrue(trace.events().stream().anyMatch(e ->
                "WALLET_WITHDRAW".equals(e.eventType()) && "OUTFLOW".equals(e.direction())));
        assertTrue(trace.events().stream().anyMatch(e ->
                "WALLET_REFUND".equals(e.eventType()) && "INFLOW".equals(e.direction())));
    }

    @Test
    void ensureDefaultSePaySourceAccountAndBackfill_createsAccountAndLinksHistoricalInflows() {
        ReflectionTestUtils.setField(service, "sepayBankName", "MB");
        ReflectionTestUtils.setField(service, "sepayBankAccountNumber", "0963646027");
        ReflectionTestUtils.setField(service, "sepayBankAccountName", "Pham Do Dinh Phat");

        when(accountRepository.findFirstByAccountNumberOrderByCreatedAtAsc("0963646027"))
                .thenReturn(Optional.empty());
        when(accountRepository.existsByInternalCodeIgnoreCase("SL-SEPAY-MAIN")).thenReturn(false);
        when(accountRepository.save(any(PlatformFundSourceAccount.class))).thenAnswer(inv -> {
            PlatformFundSourceAccount acc = inv.getArgument(0);
            acc.setId(UUID.randomUUID());
            return acc;
        });

        FundSourceTransaction historical = new FundSourceTransaction();
        historical.setId(UUID.randomUUID());
        historical.setDirection(FundFlowDirection.INFLOW);
        historical.setTransactionType(FundSourceTransactionType.USER_DEPOSIT);
        historical.setSepayTransactionId(998877L);
        historical.setSourceAccountId(null);
        historical.setSourceAccountCodeSnapshot("NOT_RECORDED");
        historical.setReconciliationStatus(FundReconciliationStatus.NOT_RECORDED);
        historical.setTransactionStatus(FundTransactionStatus.RECORDED);

        when(transactionRepository.findBySourceAccountIdIsNullAndDirectionAndTransactionTypeInAndTransactionStatusNot(
                eq(FundFlowDirection.INFLOW), any(), eq(FundTransactionStatus.CANCELLED)))
                .thenReturn(List.of(historical));
        when(transactionRepository.save(any(FundSourceTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        service.ensureDefaultSePaySourceAccountAndBackfill();

        ArgumentCaptor<PlatformFundSourceAccount> accCaptor = ArgumentCaptor.forClass(PlatformFundSourceAccount.class);
        verify(accountRepository).save(accCaptor.capture());
        PlatformFundSourceAccount created = accCaptor.getValue();
        assertEquals("SL-SEPAY-MAIN", created.getInternalCode());
        assertEquals("MB Bank", created.getBankName());
        assertEquals(FundSourcePurpose.BOTH, created.getPurpose());
        assertTrue(created.isAllowStaffWithdrawal());
        assertEquals(FundSourceAccountStatus.ACTIVE, created.getStatus());

        assertEquals(created.getId(), historical.getSourceAccountId());
        assertEquals("SL-SEPAY-MAIN", historical.getSourceAccountCodeSnapshot());
        assertEquals(FundReconciliationStatus.PENDING_RECONCILIATION, historical.getReconciliationStatus());
    }

    @Test
    void ensureDefaultSePaySourceAccountAndBackfill_respectsExistingAdminInactiveAccount() {
        ReflectionTestUtils.setField(service, "sepayBankName", "MB");
        ReflectionTestUtils.setField(service, "sepayBankAccountNumber", "0963646027");
        ReflectionTestUtils.setField(service, "sepayBankAccountName", "Pham Do Dinh Phat");

        PlatformFundSourceAccount adminDisabled = new PlatformFundSourceAccount();
        adminDisabled.setId(UUID.randomUUID());
        adminDisabled.setInternalCode("SL-SEPAY-MAIN");
        adminDisabled.setAccountNumber("0963646027");
        adminDisabled.setStatus(FundSourceAccountStatus.INACTIVE);
        adminDisabled.setAllowStaffWithdrawal(false);

        when(accountRepository.findFirstByAccountNumberOrderByCreatedAtAsc("0963646027"))
                .thenReturn(Optional.of(adminDisabled));

        service.ensureDefaultSePaySourceAccountAndBackfill();

        verify(accountRepository, never()).save(any());
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void assignSourceAccountToTransaction_unlocksNotRecordedAndSyncsWithdrawal() {
        PlatformFundSourceAccount source = buildActivePayoutAccount();
        WalletWithdrawal withdrawal = buildTransferredWithdrawal();

        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setTransactionCode("FS-20261209-001");
        tx.setDirection(FundFlowDirection.OUTFLOW);
        tx.setTransactionType(FundSourceTransactionType.USER_WITHDRAWAL);
        tx.setWithdrawalId(withdrawal.getId());
        tx.setSourceAccountId(null);
        tx.setSourceAccountCodeSnapshot("NOT_RECORDED");
        tx.setReconciliationStatus(FundReconciliationStatus.NOT_RECORDED);
        tx.setTransactionStatus(FundTransactionStatus.RECORDED);
        tx.setTransferStatus(FundTransferStatus.RECORDED);
        tx.setAmount(new BigDecimal("500000.00"));
        tx.setCurrency("VND");

        when(transactionRepository.findByIdForUpdate(tx.getId())).thenReturn(Optional.of(tx));
        when(accountRepository.findById(source.getId())).thenReturn(Optional.of(source));
        when(transactionRepository.existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNotAndIdNot(
                eq(source.getId()), eq("FT-999888"), eq(FundTransactionStatus.CANCELLED), eq(tx.getId())))
                .thenReturn(false);
        when(transactionRepository.save(any(FundSourceTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(walletWithdrawalRepository.findById(withdrawal.getId())).thenReturn(Optional.of(withdrawal));
        when(historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId())).thenReturn(List.of());

        FundSourceTransactionResponse res = service.assignSourceAccountToTransaction(
                tx.getId(),
                new FundSourceAssignAccountRequest(source.getId(), "Đã đối chiếu sao kê ngân hàng", "FT-999888"),
                adminId
        );

        assertEquals(source.getId(), res.sourceAccountId());
        assertEquals(source.getInternalCode(), res.sourceAccountCode());
        assertEquals(FundReconciliationStatus.PENDING_RECONCILIATION, res.reconciliationStatus());
        assertEquals("FT-999888", res.externalBankReference());
        assertEquals(source.getId(), withdrawal.getSourceAccountId());
        assertEquals("FT-999888", withdrawal.getBankTransactionRef());
        verify(walletWithdrawalRepository).save(withdrawal);
    }

    @Test
    void assignSourceAccountToTransaction_rejectsIncompatiblePurpose() {
        PlatformFundSourceAccount inflowOnly = buildActivePayoutAccount();
        inflowOnly.setPurpose(FundSourcePurpose.INFLOW_ONLY);

        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setId(UUID.randomUUID());
        tx.setDirection(FundFlowDirection.OUTFLOW);
        tx.setSourceAccountId(null);
        tx.setTransactionStatus(FundTransactionStatus.RECORDED);

        when(transactionRepository.findByIdForUpdate(tx.getId())).thenReturn(Optional.of(tx));
        when(accountRepository.findById(inflowOnly.getId())).thenReturn(Optional.of(inflowOnly));

        assertThrows(BadRequestException.class, () -> service.assignSourceAccountToTransaction(
                tx.getId(),
                new FundSourceAssignAccountRequest(inflowOnly.getId(), "Thử gán sai mục đích", null),
                adminId
        ));
    }

    private PlatformFundSourceAccount buildActivePayoutAccount() {
        PlatformFundSourceAccount account = new PlatformFundSourceAccount();
        account.setId(UUID.randomUUID());
        account.setInternalCode("SL-SRC-VCB-OUT-01");
        account.setBankCode("VCB");
        account.setBankName("Vietcombank");
        account.setAccountHolderName("CONG TY SECONDLIFE");
        account.setAccountNumber("01234567899876");
        account.setAccountType(FundSourceAccountType.PAYOUT);
        account.setPurpose(FundSourcePurpose.OUTFLOW_ONLY);
        account.setAllowStaffWithdrawal(true);
        account.setStatus(FundSourceAccountStatus.ACTIVE);
        return account;
    }

    private WalletWithdrawal buildTransferredWithdrawal() {
        User owner = new User();
        owner.setId(userId);
        owner.setEmail("seller@secondlife.vn");

        WalletWithdrawal w = new WalletWithdrawal(owner, new BigDecimal("500000"), "TCB", "19033334444", "NGUYEN VAN B");
        w.setId(UUID.randomUUID());
        w.setRequestCode("SLWD-TEST12345678");
        w.setBankName("Techcombank");
        w.setStatus("TRANSFERRED_AWAITING_REVIEW");
        Instant now = Instant.now();
        w.setTransferredAt(now);
        w.setNotificationAt(now);
        w.setDisputeDeadline(now.plusSeconds(48L * 3600));
        w.setEvidenceUrl("/api/v1/wallets/withdrawals/evidence/" + w.getId());
        return w;
    }
}
