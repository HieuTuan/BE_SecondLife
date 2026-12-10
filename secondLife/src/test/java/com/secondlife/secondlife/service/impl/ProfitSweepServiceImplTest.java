package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.ProfitSweepCancelRequest;
import com.secondlife.secondlife.dto.request.ProfitSweepCreateRequest;
import com.secondlife.secondlife.dto.response.ProfitSweepResponse;
import com.secondlife.secondlife.entity.FundSourceTransaction;
import com.secondlife.secondlife.entity.PlatformFundSourceAccount;
import com.secondlife.secondlife.entity.PlatformProfitSweep;
import com.secondlife.secondlife.entity.SystemWallet;
import com.secondlife.secondlife.enums.FundFlowDirection;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.FundSourceAccountStatus;
import com.secondlife.secondlife.enums.FundSourceAccountType;
import com.secondlife.secondlife.enums.FundSourcePurpose;
import com.secondlife.secondlife.enums.FundSourceTransactionType;
import com.secondlife.secondlife.enums.FundTransactionStatus;
import com.secondlife.secondlife.enums.FundTransferStatus;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.repository.FundSourceTransactionHistoryRepository;
import com.secondlife.secondlife.repository.FundSourceTransactionRepository;
import com.secondlife.secondlife.repository.PlatformFundSourceAccountRepository;
import com.secondlife.secondlife.repository.PlatformProfitSweepRepository;
import com.secondlife.secondlife.repository.SystemWalletRepository;
import com.secondlife.secondlife.repository.SystemWalletTransactionRepository;
import com.secondlife.secondlife.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfitSweepServiceImplTest {

    @Mock private PlatformProfitSweepRepository sweepRepository;
    @Mock private PlatformFundSourceAccountRepository accountRepository;
    @Mock private FundSourceTransactionRepository fundTransactionRepository;
    @Mock private FundSourceTransactionHistoryRepository fundHistoryRepository;
    @Mock private SystemWalletRepository systemWalletRepository;
    @Mock private SystemWalletTransactionRepository systemWalletTransactionRepository;
    @Mock private UserRepository userRepository;

    private ProfitSweepServiceImpl service;
    private UUID adminId;
    private PlatformFundSourceAccount sepayAccount;
    private PlatformFundSourceAccount operatingAccount;
    private SystemWallet systemWallet;

    @BeforeEach
    void setUp() {
        service = new ProfitSweepServiceImpl(
                sweepRepository,
                accountRepository,
                fundTransactionRepository,
                fundHistoryRepository,
                systemWalletRepository,
                systemWalletTransactionRepository,
                userRepository
        );
        adminId = UUID.randomUUID();

        sepayAccount = new PlatformFundSourceAccount();
        sepayAccount.setId(UUID.randomUUID());
        sepayAccount.setInternalCode("SL-SEPAY-MAIN");
        sepayAccount.setBankCode("MB");
        sepayAccount.setBankName("MB Bank");
        sepayAccount.setAccountHolderName("SECONDLIFE");
        sepayAccount.setAccountNumber("0963646027");
        sepayAccount.setAccountType(FundSourceAccountType.PAYOUT);
        sepayAccount.setPurpose(FundSourcePurpose.BOTH);
        sepayAccount.setStatus(FundSourceAccountStatus.ACTIVE);

        operatingAccount = new PlatformFundSourceAccount();
        operatingAccount.setId(UUID.randomUUID());
        operatingAccount.setInternalCode("SL-OPERATING-PROFIT");
        operatingAccount.setBankCode("VCB");
        operatingAccount.setBankName("Vietcombank");
        operatingAccount.setAccountHolderName("CONG TY SECONDLIFE");
        operatingAccount.setAccountNumber("0123456789000");
        operatingAccount.setAccountType(FundSourceAccountType.OPERATING);
        operatingAccount.setPurpose(FundSourcePurpose.OPERATING_RESERVE);
        operatingAccount.setStatus(FundSourceAccountStatus.ACTIVE);

        systemWallet = new SystemWallet();
        systemWallet.setId(SystemWallet.MAIN);
        systemWallet.setRevenueBalance(new BigDecimal("1000000.00"));
    }

    @Test
    void createSweep_recordsPairedOutflowAndInflowTransactions() {
        when(systemWalletRepository.findByIdForUpdate(SystemWallet.MAIN)).thenReturn(Optional.of(systemWallet));
        when(systemWalletTransactionRepository.getTotalUnfundedExpense()).thenReturn(new BigDecimal("100000.00"));
        when(sweepRepository.sumActiveSweptAmount()).thenReturn(new BigDecimal("200000.00"));
        when(sweepRepository.countByStatusNot("CANCELLED")).thenReturn(1L);
        when(accountRepository.findById(sepayAccount.getId())).thenReturn(Optional.of(sepayAccount));
        when(accountRepository.findById(operatingAccount.getId())).thenReturn(Optional.of(operatingAccount));
        when(fundTransactionRepository.existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNot(
                eq(sepayAccount.getId()), eq("FT-SWEEP-001"), eq(FundTransactionStatus.CANCELLED)))
                .thenReturn(false);
        when(sweepRepository.saveAndFlush(any(PlatformProfitSweep.class))).thenAnswer(inv -> {
            PlatformProfitSweep s = inv.getArgument(0);
            s.setId(UUID.randomUUID());
            return s;
        });
        when(sweepRepository.save(any(PlatformProfitSweep.class))).thenAnswer(inv -> inv.getArgument(0));
        when(fundTransactionRepository.save(any(FundSourceTransaction.class))).thenAnswer(inv -> {
            FundSourceTransaction tx = inv.getArgument(0);
            if (tx.getId() == null) tx.setId(UUID.randomUUID());
            return tx;
        });
        when(userRepository.findAllById(any())).thenReturn(List.of());

        ProfitSweepResponse res = service.createSweep(new ProfitSweepCreateRequest(
                sepayAccount.getId(),
                operatingAccount.getId(),
                new BigDecimal("500000"),
                "FT-SWEEP-001",
                null,
                "Kết chuyển lợi nhuận đợt 1",
                null
        ), adminId);

        assertNotNull(res.id());
        assertEquals("RECORDED", res.status());
        assertNotNull(res.outflowTransactionId());
        assertNotNull(res.inflowTransactionId());
        assertEquals("SL-SEPAY-MAIN", res.fromSourceAccountCode());
        assertEquals("SL-OPERATING-PROFIT", res.toSourceAccountCode());

        ArgumentCaptor<FundSourceTransaction> txCaptor = ArgumentCaptor.forClass(FundSourceTransaction.class);
        verify(fundTransactionRepository, times(2)).save(txCaptor.capture());
        List<FundSourceTransaction> savedTxs = txCaptor.getAllValues();
        assertEquals(FundFlowDirection.OUTFLOW, savedTxs.get(0).getDirection());
        assertEquals(FundSourceTransactionType.PROFIT_SWEEP_OUT, savedTxs.get(0).getTransactionType());
        assertEquals(FundFlowDirection.INFLOW, savedTxs.get(1).getDirection());
        assertEquals(FundSourceTransactionType.PROFIT_SWEEP_IN, savedTxs.get(1).getTransactionType());
    }

    @Test
    void createSweep_rejectsAmountExceedingAvailableSweepableProfit() {
        when(systemWalletRepository.findByIdForUpdate(SystemWallet.MAIN)).thenReturn(Optional.of(systemWallet));
        when(systemWalletTransactionRepository.getTotalUnfundedExpense()).thenReturn(new BigDecimal("200000.00"));
        when(sweepRepository.sumActiveSweptAmount()).thenReturn(new BigDecimal("500000.00"));
        when(sweepRepository.countByStatusNot("CANCELLED")).thenReturn(2L);

        // Available = 1,000,000 - 200,000 - 500,000 = 300,000 -> requesting 350,000 must fail
        assertThrows(ConflictException.class, () -> service.createSweep(new ProfitSweepCreateRequest(
                sepayAccount.getId(),
                operatingAccount.getId(),
                new BigDecimal("350000"),
                "FT-OVER-LIMIT",
                null,
                null,
                null
        ), adminId));
    }

    @Test
    void createSweep_rejectsNonOperatingDestinationAccount() {
        PlatformFundSourceAccount payoutOnly = new PlatformFundSourceAccount();
        payoutOnly.setId(UUID.randomUUID());
        payoutOnly.setAccountType(FundSourceAccountType.PAYOUT);
        payoutOnly.setPurpose(FundSourcePurpose.OUTFLOW_ONLY);
        payoutOnly.setStatus(FundSourceAccountStatus.ACTIVE);

        when(systemWalletRepository.findByIdForUpdate(SystemWallet.MAIN)).thenReturn(Optional.of(systemWallet));
        when(systemWalletTransactionRepository.getTotalUnfundedExpense()).thenReturn(BigDecimal.ZERO);
        when(sweepRepository.sumActiveSweptAmount()).thenReturn(BigDecimal.ZERO);
        when(sweepRepository.countByStatusNot("CANCELLED")).thenReturn(0L);
        when(accountRepository.findById(sepayAccount.getId())).thenReturn(Optional.of(sepayAccount));
        when(accountRepository.findById(payoutOnly.getId())).thenReturn(Optional.of(payoutOnly));

        assertThrows(BadRequestException.class, () -> service.createSweep(new ProfitSweepCreateRequest(
                sepayAccount.getId(),
                payoutOnly.getId(),
                new BigDecimal("100000"),
                "FT-WRONG-DEST",
                null,
                null,
                null
        ), adminId));
    }

    @Test
    void cancelSweep_reversesBothPairedTransactions() {
        UUID sweepId = UUID.randomUUID();
        UUID outTxId = UUID.randomUUID();
        UUID inTxId = UUID.randomUUID();

        PlatformProfitSweep sweep = new PlatformProfitSweep();
        sweep.setId(sweepId);
        sweep.setSweepCode("SWP-20261209-ABC123");
        sweep.setFromSourceAccountId(sepayAccount.getId());
        sweep.setToSourceAccountId(operatingAccount.getId());
        sweep.setAmount(new BigDecimal("250000.00"));
        sweep.setCurrency("VND");
        sweep.setBankTransactionRef("FT-CANCEL-1");
        sweep.setStatus("RECORDED");
        sweep.setOutflowTransactionId(outTxId);
        sweep.setInflowTransactionId(inTxId);
        sweep.setCreatedBy(adminId);

        FundSourceTransaction outTx = new FundSourceTransaction();
        outTx.setId(outTxId);
        outTx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        outTx.setTransactionStatus(FundTransactionStatus.RECORDED);
        outTx.setTransferStatus(FundTransferStatus.RECORDED);

        FundSourceTransaction inTx = new FundSourceTransaction();
        inTx.setId(inTxId);
        inTx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        inTx.setTransactionStatus(FundTransactionStatus.RECORDED);
        inTx.setTransferStatus(FundTransferStatus.RECORDED);

        when(systemWalletRepository.findByIdForUpdate(SystemWallet.MAIN)).thenReturn(Optional.of(systemWallet));
        when(sweepRepository.findByIdForUpdate(sweepId)).thenReturn(Optional.of(sweep));
        when(sweepRepository.save(any(PlatformProfitSweep.class))).thenAnswer(inv -> inv.getArgument(0));
        when(fundTransactionRepository.findByIdForUpdate(outTxId)).thenReturn(Optional.of(outTx));
        when(fundTransactionRepository.findByIdForUpdate(inTxId)).thenReturn(Optional.of(inTx));
        when(accountRepository.findAllById(any())).thenReturn(List.of(sepayAccount, operatingAccount));
        when(userRepository.findAllById(any())).thenReturn(List.of());

        ProfitSweepResponse res = service.cancelSweep(
                sweepId,
                new ProfitSweepCancelRequest("Nhập sai mã giao dịch ngân hàng"),
                adminId
        );

        assertEquals("CANCELLED", res.status());
        assertEquals(FundTransactionStatus.CANCELLED, outTx.getTransactionStatus());
        assertEquals(FundReconciliationStatus.REVERSED, outTx.getReconciliationStatus());
        assertEquals(FundTransactionStatus.CANCELLED, inTx.getTransactionStatus());
        assertEquals(FundReconciliationStatus.REVERSED, inTx.getReconciliationStatus());
    }
}
