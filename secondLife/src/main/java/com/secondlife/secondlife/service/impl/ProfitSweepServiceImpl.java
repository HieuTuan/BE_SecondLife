package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.common.FinanceFormatUtils;
import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.ProfitSweepCancelRequest;
import com.secondlife.secondlife.dto.request.ProfitSweepCreateRequest;
import com.secondlife.secondlife.dto.response.ProfitSweepResponse;
import com.secondlife.secondlife.dto.response.ProfitSweepSummaryResponse;
import com.secondlife.secondlife.entity.FundSourceTransaction;
import com.secondlife.secondlife.entity.FundSourceTransactionHistory;
import com.secondlife.secondlife.entity.PlatformFundSourceAccount;
import com.secondlife.secondlife.entity.PlatformProfitSweep;
import com.secondlife.secondlife.entity.SystemWallet;
import com.secondlife.secondlife.entity.User;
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
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.repository.FundSourceTransactionHistoryRepository;
import com.secondlife.secondlife.repository.FundSourceTransactionRepository;
import com.secondlife.secondlife.repository.PlatformFundSourceAccountRepository;
import com.secondlife.secondlife.repository.PlatformProfitSweepRepository;
import com.secondlife.secondlife.repository.SystemWalletRepository;
import com.secondlife.secondlife.repository.SystemWalletTransactionRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.ProfitSweepService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProfitSweepServiceImpl implements ProfitSweepService {

    private static final String STATUS_RECORDED = "RECORDED";
    private static final String STATUS_CANCELLED = "CANCELLED";
    private static final DateTimeFormatter CODE_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final PlatformProfitSweepRepository sweepRepository;
    private final PlatformFundSourceAccountRepository accountRepository;
    private final FundSourceTransactionRepository fundTransactionRepository;
    private final FundSourceTransactionHistoryRepository fundHistoryRepository;
    private final SystemWalletRepository systemWalletRepository;
    private final SystemWalletTransactionRepository systemWalletTransactionRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public ProfitSweepSummaryResponse getSummary() {
        SystemWallet wallet = systemWalletRepository.findById(SystemWallet.MAIN).orElse(null);
        return buildSummary(wallet);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProfitSweepResponse> getSweeps(Pageable pageable) {
        Page<PlatformProfitSweep> page = sweepRepository.findAllByOrderBySweptAtDescCreatedAtDesc(pageable);
        if (page.isEmpty()) {
            return PageResponse.from(page.map(s -> toResponse(s, Map.of(), Map.of())));
        }

        Set<UUID> accountIds = new HashSet<>();
        Set<UUID> userIds = new HashSet<>();
        for (PlatformProfitSweep s : page.getContent()) {
            accountIds.add(s.getFromSourceAccountId());
            accountIds.add(s.getToSourceAccountId());
            if (s.getCreatedBy() != null) userIds.add(s.getCreatedBy());
            if (s.getCancelledBy() != null) userIds.add(s.getCancelledBy());
        }

        Map<UUID, PlatformFundSourceAccount> accountsById = new HashMap<>();
        accountRepository.findAllById(accountIds).forEach(a -> accountsById.put(a.getId(), a));
        Map<UUID, String> userNames = resolveUserNames(userIds);

        return PageResponse.from(page.map(s -> toResponse(s, accountsById, userNames)));
    }

    @Override
    @Transactional
    public ProfitSweepResponse createSweep(ProfitSweepCreateRequest request, UUID adminId) {
        if (request.fromSourceAccountId().equals(request.toSourceAccountId())) {
            throw new BadRequestException("Tài khoản nguồn xuất và tài khoản đích nhận lợi nhuận không được trùng nhau");
        }

        BigDecimal amount = FinanceFormatUtils.scaleMoney(request.amount());
        if (amount.signum() <= 0) {
            throw new BadRequestException("Số tiền kết chuyển lợi nhuận phải lớn hơn 0");
        }

        String bankRef = FinanceFormatUtils.trimToNull(request.bankTransactionRef());
        if (bankRef == null || bankRef.length() < 3) {
            throw new BadRequestException("Vui lòng nhập mã giao dịch ngân hàng (tối thiểu 3 ký tự)");
        }

        // Lock SystemWallet.MAIN first to prevent concurrent sweeps from exceeding availableSweepableProfit
        SystemWallet wallet = systemWalletRepository.findByIdForUpdate(SystemWallet.MAIN)
                .orElseThrow(() -> new ConflictException("Ví hệ thống chưa được khởi tạo"));

        ProfitSweepSummaryResponse currentSummary = buildSummary(wallet);
        if (amount.compareTo(currentSummary.availableSweepableProfit()) > 0) {
            throw new ConflictException(String.format(
                    "Số tiền kết chuyển (%s đ) vượt quá lợi nhuận khả dụng có thể kết chuyển (%s đ)",
                    amount.toPlainString(),
                    currentSummary.availableSweepableProfit().toPlainString()
            ));
        }

        PlatformFundSourceAccount fromAccount = accountRepository.findById(request.fromSourceAccountId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nguồn xuất tiền"));
        if (fromAccount.getStatus() != FundSourceAccountStatus.ACTIVE) {
            throw new BadRequestException("Tài khoản nguồn xuất tiền đang tạm ngưng hoạt động");
        }
        if (fromAccount.getPurpose() == FundSourcePurpose.INFLOW_ONLY) {
            throw new BadRequestException("Tài khoản nguồn xuất tiền chỉ dùng để nhận tiền vào, không thể xuất lợi nhuận");
        }

        PlatformFundSourceAccount toAccount = accountRepository.findById(request.toSourceAccountId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản đích nhận lợi nhuận"));
        if (toAccount.getStatus() != FundSourceAccountStatus.ACTIVE) {
            throw new BadRequestException("Tài khoản đích nhận lợi nhuận đang tạm ngưng hoạt động");
        }
        if (toAccount.getAccountType() != FundSourceAccountType.OPERATING
                && toAccount.getPurpose() != FundSourcePurpose.OPERATING_RESERVE) {
            throw new BadRequestException("Tài khoản đích phải là tài khoản vận hành/lợi nhuận (OPERATING)");
        }

        if (fundTransactionRepository.existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNot(
                fromAccount.getId(), bankRef, FundTransactionStatus.CANCELLED)) {
            throw new ConflictException("Mã giao dịch ngân hàng đã tồn tại trên tài khoản nguồn xuất tiền");
        }

        Instant now = Instant.now();
        Instant sweptAt = request.sweptAt() != null ? request.sweptAt() : now;
        String sweepCode = generateCode("SWP", sweptAt);
        String note = FinanceFormatUtils.trimToNull(request.note());
        String evidenceUrl = FinanceFormatUtils.trimToNull(request.evidenceUrl());

        PlatformProfitSweep sweep = new PlatformProfitSweep();
        sweep.setSweepCode(sweepCode);
        sweep.setFromSourceAccountId(fromAccount.getId());
        sweep.setToSourceAccountId(toAccount.getId());
        sweep.setAmount(amount);
        sweep.setCurrency("VND");
        sweep.setBankTransactionRef(bankRef);
        sweep.setEvidenceUrl(evidenceUrl);
        sweep.setNote(note);
        sweep.setStatus(STATUS_RECORDED);
        sweep.setSweptAt(sweptAt);
        sweep.setCreatedBy(adminId);
        PlatformProfitSweep savedSweep = sweepRepository.saveAndFlush(sweep);

        // Paired OUTFLOW on source bank account
        FundSourceTransaction outflowTx = buildPairedTransaction(
                savedSweep,
                fromAccount,
                toAccount,
                FundFlowDirection.OUTFLOW,
                FundSourceTransactionType.PROFIT_SWEEP_OUT,
                bankRef,
                "Kết chuyển lợi nhuận " + sweepCode + " sang " + toAccount.getInternalCode(),
                evidenceUrl,
                sweptAt,
                adminId
        );
        FundSourceTransaction savedOutflow = fundTransactionRepository.save(outflowTx);
        saveHistory(savedOutflow.getId(), null, FundReconciliationStatus.PENDING_RECONCILIATION,
                "PROFIT_SWEEP_RECORDED",
                "Ghi nhận kết chuyển lợi nhuận " + sweepCode + " từ " + fromAccount.getInternalCode() + " sang " + toAccount.getInternalCode(),
                adminId);

        // Paired INFLOW on destination OPERATING bank account
        FundSourceTransaction inflowTx = buildPairedTransaction(
                savedSweep,
                toAccount,
                fromAccount,
                FundFlowDirection.INFLOW,
                FundSourceTransactionType.PROFIT_SWEEP_IN,
                bankRef,
                "Nhận kết chuyển lợi nhuận " + sweepCode + " từ " + fromAccount.getInternalCode(),
                evidenceUrl,
                sweptAt,
                adminId
        );
        FundSourceTransaction savedInflow = fundTransactionRepository.save(inflowTx);
        saveHistory(savedInflow.getId(), null, FundReconciliationStatus.PENDING_RECONCILIATION,
                "PROFIT_SWEEP_RECORDED",
                "Ghi nhận nhận kết chuyển lợi nhuận " + sweepCode + " từ " + fromAccount.getInternalCode(),
                adminId);

        savedSweep.setOutflowTransactionId(savedOutflow.getId());
        savedSweep.setInflowTransactionId(savedInflow.getId());
        savedSweep = sweepRepository.save(savedSweep);

        Map<UUID, PlatformFundSourceAccount> accountsById = Map.of(
                fromAccount.getId(), fromAccount,
                toAccount.getId(), toAccount
        );
        Map<UUID, String> userNames = resolveUserNames(adminId == null ? Set.of() : Set.of(adminId));
        return toResponse(savedSweep, accountsById, userNames);
    }

    @Override
    @Transactional
    public ProfitSweepResponse cancelSweep(UUID id, ProfitSweepCancelRequest request, UUID adminId) {
        String reason = FinanceFormatUtils.trimToNull(request.reason());
        if (reason == null || reason.length() < 3) {
            throw new BadRequestException("Vui lòng nhập lý do hủy phiếu kết chuyển (tối thiểu 3 ký tự)");
        }

        // Lock SystemWallet.MAIN first to preserve lock ordering
        systemWalletRepository.findByIdForUpdate(SystemWallet.MAIN);

        PlatformProfitSweep sweep = sweepRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu kết chuyển lợi nhuận"));

        if (STATUS_CANCELLED.equalsIgnoreCase(sweep.getStatus())) {
            throw new ConflictException("Phiếu kết chuyển lợi nhuận này đã được hủy trước đó");
        }

        sweep.setStatus(STATUS_CANCELLED);
        sweep.setCancelledBy(adminId);
        sweep.setCancelledAt(Instant.now());
        sweep.setCancelReason(reason);
        PlatformProfitSweep saved = sweepRepository.save(sweep);

        cancelPairedTransaction(saved.getOutflowTransactionId(), saved.getSweepCode(), reason, adminId);
        cancelPairedTransaction(saved.getInflowTransactionId(), saved.getSweepCode(), reason, adminId);

        Map<UUID, PlatformFundSourceAccount> accountsById = new HashMap<>();
        accountRepository.findAllById(List.of(saved.getFromSourceAccountId(), saved.getToSourceAccountId()))
                .forEach(a -> accountsById.put(a.getId(), a));
        Set<UUID> actorIds = new HashSet<>();
        if (saved.getCreatedBy() != null) actorIds.add(saved.getCreatedBy());
        if (saved.getCancelledBy() != null) actorIds.add(saved.getCancelledBy());
        return toResponse(saved, accountsById, resolveUserNames(actorIds));
    }

    private ProfitSweepSummaryResponse buildSummary(SystemWallet wallet) {
        BigDecimal grossRevenue = wallet != null ? FinanceFormatUtils.scaleMoney(wallet.getRevenueBalance()) : FinanceFormatUtils.ZERO;
        BigDecimal totalUnfunded = FinanceFormatUtils.scaleMoney(systemWalletTransactionRepository.getTotalUnfundedExpense());
        BigDecimal estimatedNetProfit = FinanceFormatUtils.scaleMoney(grossRevenue.subtract(totalUnfunded));
        BigDecimal totalSwept = FinanceFormatUtils.scaleMoney(sweepRepository.sumActiveSweptAmount());
        BigDecimal available = estimatedNetProfit.subtract(totalSwept).max(FinanceFormatUtils.ZERO);
        long count = sweepRepository.countByStatusNot(STATUS_CANCELLED);
        return new ProfitSweepSummaryResponse(
                grossRevenue,
                totalUnfunded,
                estimatedNetProfit,
                totalSwept,
                FinanceFormatUtils.scaleMoney(available),
                count
        );
    }

    private FundSourceTransaction buildPairedTransaction(PlatformProfitSweep sweep,
                                                         PlatformFundSourceAccount ownerAccount,
                                                         PlatformFundSourceAccount counterpartyAccount,
                                                         FundFlowDirection direction,
                                                         FundSourceTransactionType txType,
                                                         String bankRef,
                                                         String description,
                                                         String evidenceUrl,
                                                         Instant sweptAt,
                                                         UUID adminId) {
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setTransactionCode(generateCode("FS", sweptAt));
        tx.setSourceAccountId(ownerAccount.getId());
        tx.setSourceAccountCodeSnapshot(ownerAccount.getInternalCode());
        tx.setSourceBankNameSnapshot(ownerAccount.getBankName());
        tx.setSourceAccountNumberMasked(FinanceFormatUtils.maskAccountNumber(ownerAccount.getAccountNumber()));
        tx.setSourceAccountHolderSnapshot(ownerAccount.getAccountHolderName());
        tx.setDirection(direction);
        tx.setTransactionType(txType);
        tx.setReferenceType("PROFIT_SWEEP");
        tx.setReferenceId(sweep.getId());
        tx.setReferenceCode(sweep.getSweepCode());
        tx.setAmount(sweep.getAmount());
        tx.setCurrency(sweep.getCurrency());
        tx.setExternalBankReference(bankRef);
        tx.setTransferDescription(description);
        tx.setDestinationBankCode(counterpartyAccount.getBankCode());
        tx.setDestinationBankName(counterpartyAccount.getBankName());
        tx.setDestinationAccountNumber(counterpartyAccount.getAccountNumber());
        tx.setDestinationAccountHolder(counterpartyAccount.getAccountHolderName());
        tx.setConfirmedByStaffId(adminId);
        tx.setEvidenceUrl(evidenceUrl);
        tx.setTransferStatus(FundTransferStatus.RECORDED);
        tx.setTransactionStatus(FundTransactionStatus.RECORDED);
        tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        tx.setOccurredAt(sweptAt);
        tx.setTransferredAt(sweptAt);
        return tx;
    }

    private void cancelPairedTransaction(UUID txId, String sweepCode, String reason, UUID adminId) {
        if (txId == null) return;
        fundTransactionRepository.findByIdForUpdate(txId).ifPresent(tx -> {
            FundReconciliationStatus oldStatus = tx.getReconciliationStatus();
            tx.setTransactionStatus(FundTransactionStatus.CANCELLED);
            tx.setReconciliationStatus(FundReconciliationStatus.REVERSED);
            tx.setTransferStatus(FundTransferStatus.REVERSED);
            fundTransactionRepository.save(tx);
            saveHistory(tx.getId(), oldStatus, FundReconciliationStatus.REVERSED,
                    "PROFIT_SWEEP_CANCELLED",
                    "Hủy phiếu kết chuyển lợi nhuận " + sweepCode + ": " + reason,
                    adminId);
        });
    }

    private void saveHistory(UUID txId,
                             FundReconciliationStatus oldStatus,
                             FundReconciliationStatus newStatus,
                             String action,
                             String reason,
                             UUID adminId) {
        FundSourceTransactionHistory history = new FundSourceTransactionHistory();
        history.setFundTransactionId(txId);
        history.setOldReconciliationStatus(oldStatus);
        history.setNewReconciliationStatus(newStatus);
        history.setAction(action);
        history.setReason(reason);
        history.setActorId(adminId);
        history.setActorRole("ADMIN");
        fundHistoryRepository.save(history);
    }

    private ProfitSweepResponse toResponse(PlatformProfitSweep s,
                                           Map<UUID, PlatformFundSourceAccount> accountsById,
                                           Map<UUID, String> userNames) {
        PlatformFundSourceAccount fromAcc = accountsById.get(s.getFromSourceAccountId());
        PlatformFundSourceAccount toAcc = accountsById.get(s.getToSourceAccountId());
        return new ProfitSweepResponse(
                s.getId(),
                s.getSweepCode(),
                s.getFromSourceAccountId(),
                fromAcc != null ? fromAcc.getInternalCode() : null,
                fromAcc != null ? fromAcc.getBankName() : null,
                fromAcc != null ? FinanceFormatUtils.maskAccountNumber(fromAcc.getAccountNumber()) : null,
                s.getToSourceAccountId(),
                toAcc != null ? toAcc.getInternalCode() : null,
                toAcc != null ? toAcc.getBankName() : null,
                toAcc != null ? FinanceFormatUtils.maskAccountNumber(toAcc.getAccountNumber()) : null,
                FinanceFormatUtils.scaleMoney(s.getAmount()),
                s.getCurrency(),
                s.getBankTransactionRef(),
                s.getEvidenceUrl(),
                s.getNote(),
                s.getStatus(),
                s.getOutflowTransactionId(),
                s.getInflowTransactionId(),
                s.getSweptAt(),
                s.getCreatedBy(),
                s.getCreatedBy() == null ? null : userNames.get(s.getCreatedBy()),
                s.getCancelledBy(),
                s.getCancelledBy() == null ? null : userNames.get(s.getCancelledBy()),
                s.getCancelledAt(),
                s.getCancelReason(),
                s.getCreatedAt()
        );
    }

    private Map<UUID, String> resolveUserNames(Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> map = new HashMap<>();
        for (User u : userRepository.findAllById(userIds)) {
            String fullName = u.getProfile() != null ? FinanceFormatUtils.trimToNull(u.getProfile().getFullName()) : null;
            map.put(u.getId(), fullName != null ? fullName : u.getEmail());
        }
        return map;
    }

    private String generateCode(String prefix, Instant at) {
        String datePart = CODE_DATE_FORMAT.format(at != null ? at : Instant.now());
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        return prefix + "-" + datePart + "-" + randomPart;
    }
}
