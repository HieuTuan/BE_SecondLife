package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.common.FinanceFormatUtils;
import com.secondlife.secondlife.dto.request.FundReconciliationUpdateRequest;
import com.secondlife.secondlife.dto.request.FundSourceAssignAccountRequest;
import com.secondlife.secondlife.dto.request.FundSourceStatusUpdateRequest;
import com.secondlife.secondlife.dto.request.PlatformFundSourceAccountRequest;
import com.secondlife.secondlife.dto.response.FinancialTraceEventResponse;
import com.secondlife.secondlife.dto.response.FundFlowSummaryResponse;
import com.secondlife.secondlife.dto.response.FundSourceTransactionHistoryResponse;
import com.secondlife.secondlife.dto.response.FundSourceTransactionResponse;
import com.secondlife.secondlife.dto.response.PlatformFundSourceAccountAuditResponse;
import com.secondlife.secondlife.dto.response.PlatformFundSourceAccountResponse;
import com.secondlife.secondlife.dto.response.StaffFundSourceOptionResponse;
import com.secondlife.secondlife.dto.response.TransactionFlowTraceResponse;
import com.secondlife.secondlife.entity.DepositRequest;
import com.secondlife.secondlife.entity.FundSourceTransaction;
import com.secondlife.secondlife.entity.FundSourceTransactionHistory;
import com.secondlife.secondlife.entity.LalamovePayment;
import com.secondlife.secondlife.entity.LalamovePaymentAllocation;
import com.secondlife.secondlife.entity.Order;
import com.secondlife.secondlife.entity.OrderCommissionSnapshot;
import com.secondlife.secondlife.entity.OrderSettlement;
import com.secondlife.secondlife.entity.PlatformFundSourceAccount;
import com.secondlife.secondlife.entity.PlatformFundSourceAccountAudit;
import com.secondlife.secondlife.entity.Shipment;
import com.secondlife.secondlife.entity.SystemWallet;
import com.secondlife.secondlife.entity.SystemWalletTransaction;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.entity.WalletTransaction;
import com.secondlife.secondlife.entity.WalletWithdrawal;
import com.secondlife.secondlife.enums.FinancialTraceLayer;
import com.secondlife.secondlife.enums.FundFlowDirection;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.FundSourceAccountStatus;
import com.secondlife.secondlife.enums.FundSourceAccountType;
import com.secondlife.secondlife.enums.FundSourcePurpose;
import com.secondlife.secondlife.enums.FundSourceTransactionType;
import com.secondlife.secondlife.enums.FundTransactionStatus;
import com.secondlife.secondlife.enums.FundTransferStatus;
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
import com.secondlife.secondlife.service.FundSourceService;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class FundSourceServiceImpl implements FundSourceService {

    private static final BigDecimal ZERO = FinanceFormatUtils.ZERO;
    private static final String DEFAULT_SEPAY_INTERNAL_CODE = "SL-SEPAY-MAIN";
    private static final Instant MAX_INSTANT = Instant.parse("9999-12-31T23:59:59Z");
    private static final DateTimeFormatter CODE_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final PlatformFundSourceAccountRepository accountRepository;
    private final PlatformFundSourceAccountAuditRepository auditRepository;
    private final FundSourceTransactionRepository transactionRepository;
    private final FundSourceTransactionHistoryRepository historyRepository;
    private final SePayTransferReceiptRepository sePayTransferReceiptRepository;
    private final UserWalletRepository userWalletRepository;
    private final SystemWalletRepository systemWalletRepository;
    private final WalletWithdrawalRepository walletWithdrawalRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final UserRepository userRepository;
    private final DepositRequestRepository depositRequestRepository;
    private final OrderRepository orderRepository;
    private final SystemWalletTransactionRepository systemWalletTransactionRepository;
    private final ShipmentRepository shipmentRepository;
    private final LalamovePaymentRepository lalamovePaymentRepository;
    private final LalamovePaymentAllocationRepository lalamovePaymentAllocationRepository;
    private final OrderCommissionSnapshotRepository orderCommissionSnapshotRepository;
    private final OrderSettlementRepository orderSettlementRepository;
    private final ReturnShippingFeeRepository returnShippingFeeRepository;
    private final FundSourceMapper fundSourceMapper;

    @Value("${app.sepay.bank-name:}")
    private String sepayBankName;

    @Value("${app.sepay.bank-account-number:}")
    private String sepayBankAccountNumber;

    @Value("${app.sepay.bank-account-name:}")
    private String sepayBankAccountName;

    @Override
    @Transactional(readOnly = true)
    public List<PlatformFundSourceAccountResponse> getAllFundSourceAccounts() {
        List<PlatformFundSourceAccount> accounts = accountRepository.findAllByOrderByStatusAscCreatedAtDesc();
        Map<UUID, AccountMetrics> metricsByAccount = loadAccountMetrics();
        return accounts.stream()
                .map(account -> toAccountResponse(account, metricsByAccount.get(account.getId()), false))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PlatformFundSourceAccountResponse getFundSourceAccount(UUID id) {
        PlatformFundSourceAccount account = accountRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nguồn với mã: " + id));
        Map<UUID, AccountMetrics> metricsByAccount = loadAccountMetrics();
        return toAccountResponse(account, metricsByAccount.get(account.getId()), true);
    }

    @Override
    @Transactional
    public PlatformFundSourceAccountResponse createFundSourceAccount(PlatformFundSourceAccountRequest request, UUID adminId) {
        validateStaffWithdrawalEligibility(request.purpose(), request.allowStaffWithdrawal());
        String internalCode = normalizeCode(request.internalCode());
        if (accountRepository.existsByInternalCodeIgnoreCase(internalCode)) {
            throw new ConflictException("Mã định danh tài khoản nguồn đã tồn tại: " + internalCode);
        }

        PlatformFundSourceAccount account = new PlatformFundSourceAccount();
        account.setInternalCode(internalCode);
        account.setBankCode(normalizeCode(request.bankCode()));
        account.setBankName(request.bankName().trim());
        account.setAccountHolderName(request.accountHolderName().trim().toUpperCase(Locale.ROOT));
        account.setAccountNumber(request.accountNumber().trim());
        account.setAccountType(request.accountType());
        account.setPurpose(request.purpose());
        account.setAllowStaffWithdrawal(request.allowStaffWithdrawal());
        account.setStatus(FundSourceAccountStatus.ACTIVE);
        account.setNote(FinanceFormatUtils.trimToNull(request.note()));
        account.setCreatedBy(adminId);
        account.setUpdatedBy(adminId);

        PlatformFundSourceAccount saved = accountRepository.save(account);

        String summary = String.format(
                "Tạo tài khoản nguồn %s (%s - %s), loại=%s, mục đích=%s, cho phép Staff rút tiền=%s",
                saved.getInternalCode(),
                saved.getBankCode(),
                FinanceFormatUtils.maskAccountNumber(saved.getAccountNumber()),
                saved.getAccountType(),
                saved.getPurpose(),
                saved.isAllowStaffWithdrawal()
        );
        saveAccountAudit(saved.getId(), "CREATE", null, saved.getStatus(), summary, FinanceFormatUtils.trimToNull(request.reason()), adminId);

        return toAccountResponse(saved, AccountMetrics.EMPTY, true);
    }

    @Override
    @Transactional
    public PlatformFundSourceAccountResponse updateFundSourceAccount(UUID id,
                                                                     PlatformFundSourceAccountRequest request,
                                                                     UUID adminId) {
        PlatformFundSourceAccount account = accountRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nguồn với mã: " + id));

        String reason = FinanceFormatUtils.trimToNull(request.reason());
        if (reason == null || reason.length() < 3) {
            throw new BadRequestException("Vui lòng nhập lý do chỉnh sửa tài khoản nguồn (tối thiểu 3 ký tự)");
        }

        validateStaffWithdrawalEligibility(request.purpose(), request.allowStaffWithdrawal());

        String internalCode = normalizeCode(request.internalCode());
        if (accountRepository.existsByInternalCodeIgnoreCaseAndIdNot(internalCode, id)) {
            throw new ConflictException("Mã định danh tài khoản nguồn đã tồn tại: " + internalCode);
        }

        List<String> changes = new ArrayList<>();
        if (!Objects.equals(account.getInternalCode(), internalCode)) {
            changes.add("internalCode: " + account.getInternalCode() + " -> " + internalCode);
            account.setInternalCode(internalCode);
        }
        String bankCode = normalizeCode(request.bankCode());
        if (!Objects.equals(account.getBankCode(), bankCode)) {
            changes.add("bankCode: " + account.getBankCode() + " -> " + bankCode);
            account.setBankCode(bankCode);
        }
        String bankName = request.bankName().trim();
        if (!Objects.equals(account.getBankName(), bankName)) {
            changes.add("bankName: " + account.getBankName() + " -> " + bankName);
            account.setBankName(bankName);
        }
        String holder = request.accountHolderName().trim().toUpperCase(Locale.ROOT);
        if (!Objects.equals(account.getAccountHolderName(), holder)) {
            changes.add("accountHolderName: " + account.getAccountHolderName() + " -> " + holder);
            account.setAccountHolderName(holder);
        }
        String newAccNum = request.accountNumber().trim();
        if (!Objects.equals(account.getAccountNumber(), newAccNum)) {
            changes.add("accountNumber: " + FinanceFormatUtils.maskAccountNumber(account.getAccountNumber())
                    + " -> " + FinanceFormatUtils.maskAccountNumber(newAccNum));
            account.setAccountNumber(newAccNum);
        }
        if (account.getAccountType() != request.accountType()) {
            changes.add("accountType: " + account.getAccountType() + " -> " + request.accountType());
            account.setAccountType(request.accountType());
        }
        if (account.getPurpose() != request.purpose()) {
            changes.add("purpose: " + account.getPurpose() + " -> " + request.purpose());
            account.setPurpose(request.purpose());
        }
        if (account.isAllowStaffWithdrawal() != request.allowStaffWithdrawal()) {
            changes.add("allowStaffWithdrawal: " + account.isAllowStaffWithdrawal()
                    + " -> " + request.allowStaffWithdrawal());
            account.setAllowStaffWithdrawal(request.allowStaffWithdrawal());
        }
        String note = FinanceFormatUtils.trimToNull(request.note());
        if (!Objects.equals(account.getNote(), note)) {
            changes.add("note updated");
            account.setNote(note);
        }
        account.setUpdatedBy(adminId);

        PlatformFundSourceAccount saved = accountRepository.save(account);
        String summary = changes.isEmpty()
                ? "Cập nhật thông tin tài khoản nguồn " + saved.getInternalCode()
                : "Cập nhật " + saved.getInternalCode() + ": " + String.join("; ", changes);
        saveAccountAudit(saved.getId(), "UPDATE", saved.getStatus(), saved.getStatus(), summary, reason, adminId);

        Map<UUID, AccountMetrics> metricsByAccount = loadAccountMetrics();
        return toAccountResponse(saved, metricsByAccount.get(saved.getId()), true);
    }

    @Override
    @Transactional
    public PlatformFundSourceAccountResponse updateFundSourceStatus(UUID id,
                                                                    FundSourceStatusUpdateRequest request,
                                                                    UUID adminId) {
        PlatformFundSourceAccount account = accountRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nguồn với mã: " + id));

        FundSourceAccountStatus oldStatus = account.getStatus();
        FundSourceAccountStatus newStatus = request.status();
        if (oldStatus == newStatus) {
            throw new BadRequestException("Tài khoản nguồn đã ở trạng thái " + newStatus);
        }

        String reason = FinanceFormatUtils.trimToNull(request.reason());
        if (newStatus == FundSourceAccountStatus.INACTIVE && (reason == null || reason.length() < 3)) {
            throw new BadRequestException("Vui lòng nhập lý do tạm ngưng tài khoản nguồn (tối thiểu 3 ký tự)");
        }

        account.setStatus(newStatus);
        account.setUpdatedBy(adminId);
        PlatformFundSourceAccount saved = accountRepository.save(account);

        String action = newStatus == FundSourceAccountStatus.ACTIVE ? "ACTIVATE" : "DEACTIVATE";
        String summary = String.format("Chuyển trạng thái tài khoản nguồn %s: %s -> %s",
                saved.getInternalCode(), oldStatus, newStatus);
        saveAccountAudit(saved.getId(), action, oldStatus, newStatus, summary, reason, adminId);

        Map<UUID, AccountMetrics> metricsByAccount = loadAccountMetrics();
        return toAccountResponse(saved, metricsByAccount.get(saved.getId()), true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PlatformFundSourceAccountAuditResponse> getFundSourceAudits(UUID sourceAccountId) {
        if (!accountRepository.existsById(sourceAccountId)) {
            throw new NotFoundException("Không tìm thấy tài khoản nguồn với mã: " + sourceAccountId);
        }
        List<PlatformFundSourceAccountAudit> audits = auditRepository.findBySourceAccountIdOrderByCreatedAtDesc(sourceAccountId);
        Set<UUID> actorIds = new HashSet<>();
        for (PlatformFundSourceAccountAudit audit : audits) {
            if (audit.getActorId() != null) {
                actorIds.add(audit.getActorId());
            }
        }
        Map<UUID, String> userNames = resolveUserNames(actorIds);
        return audits.stream()
                .map(audit -> new PlatformFundSourceAccountAuditResponse(
                        audit.getId(),
                        audit.getSourceAccountId(),
                        audit.getAction(),
                        audit.getOldStatus(),
                        audit.getNewStatus(),
                        audit.getChangeSummary(),
                        audit.getReason(),
                        audit.getActorId(),
                        audit.getActorId() == null ? null : userNames.get(audit.getActorId()),
                        audit.getCreatedAt()
                ))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StaffFundSourceOptionResponse> getActiveStaffWithdrawalSources() {
        Map<UUID, AccountMetrics> metricsByAccount = loadAccountMetrics();
        return accountRepository
                .findByStatusAndAllowStaffWithdrawalTrueOrderByInternalCodeAsc(FundSourceAccountStatus.ACTIVE)
                .stream()
                .map(account -> {
                    AccountMetrics metrics = metricsByAccount.getOrDefault(account.getId(), AccountMetrics.EMPTY);
                    return fundSourceMapper.toStaffOptionResponse(account, metrics.totalInflow(), metrics.totalOutflow());
                })
                .toList();
    }

    @Override
    @Transactional
    public FundSourceTransactionResponse recordWithdrawalTransfer(WalletWithdrawal withdrawal,
                                                                  UUID sourceAccountId,
                                                                  String bankTransactionRef,
                                                                  UUID confirmedByStaffId) {
        if (withdrawal == null || withdrawal.getId() == null) {
            throw new BadRequestException("Thông tin yêu cầu rút tiền không hợp lệ");
        }

        // Idempotent anti-duplicate guard per withdrawalId
        var existing = transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawal.getId(), FundTransactionStatus.CANCELLED);
        if (existing.isPresent()) {
            return toTransactionResponse(existing.get(), Map.of(), false, List.of());
        }

        String normalizedRef = FinanceFormatUtils.trimToNull(bankTransactionRef);
        PlatformFundSourceAccount sourceAccount = null;

        if (sourceAccountId != null) {
            sourceAccount = accountRepository.findById(sourceAccountId)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nguồn đã chọn"));
            if (sourceAccount.getStatus() != FundSourceAccountStatus.ACTIVE) {
                throw new BadRequestException("Tài khoản nguồn đang tạm ngưng hoạt động, không thể dùng để chuyển khoản rút tiền");
            }
            if (!sourceAccount.isAllowStaffWithdrawal()) {
                throw new BadRequestException("Tài khoản nguồn này không được phép dùng cho chuyển khoản rút tiền thủ công");
            }
            if (normalizedRef != null && transactionRepository
                    .existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNot(
                            sourceAccount.getId(), normalizedRef, FundTransactionStatus.CANCELLED)) {
                throw new ConflictException("Mã tham chiếu giao dịch ngân hàng đã tồn tại trên tài khoản nguồn này");
            }
        } else {
            long activePayoutCount = accountRepository.countByStatusAndAllowStaffWithdrawalTrue(FundSourceAccountStatus.ACTIVE);
            if (activePayoutCount > 0) {
                throw new BadRequestException("Vui lòng chọn tài khoản nguồn SecondLife đã sử dụng để chuyển khoản");
            }
        }

        UUID walletTransactionId = walletTransactionRepository
                .findFirstByReferenceTypeAndReferenceIdAndTypeOrderByCreatedAtAsc(
                        WalletTransactionReferenceType.WITHDRAWAL,
                        withdrawal.getId(),
                        WalletTransactionType.WITHDRAW)
                .map(WalletTransaction::getId)
                .orElse(null);

        Instant now = Instant.now();
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setTransactionCode(generateTransactionCode(now));
        if (sourceAccount != null) {
            tx.setSourceAccountId(sourceAccount.getId());
            tx.setSourceAccountCodeSnapshot(sourceAccount.getInternalCode());
            tx.setSourceBankNameSnapshot(sourceAccount.getBankName());
            tx.setSourceAccountNumberMasked(FinanceFormatUtils.maskAccountNumber(sourceAccount.getAccountNumber()));
            tx.setSourceAccountHolderSnapshot(sourceAccount.getAccountHolderName());
            tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        } else {
            tx.setSourceAccountId(null);
            tx.setSourceAccountCodeSnapshot("NOT_RECORDED");
            tx.setReconciliationStatus(FundReconciliationStatus.NOT_RECORDED);
        }

        tx.setDirection(FundFlowDirection.OUTFLOW);
        tx.setTransactionType(FundSourceTransactionType.USER_WITHDRAWAL);
        tx.setReferenceType("WITHDRAWAL");
        tx.setReferenceId(withdrawal.getId());
        tx.setReferenceCode(withdrawal.getRequestCode());
        tx.setWithdrawalId(withdrawal.getId());
        tx.setWalletTransactionId(walletTransactionId);
        tx.setAmount(FinanceFormatUtils.scaleMoney(withdrawal.getAmount()));
        tx.setCurrency("VND");
        tx.setExternalBankReference(normalizedRef);
        tx.setTransferDescription("Chuyển khoản rút tiền cho lệnh "
                + (withdrawal.getRequestCode() != null ? withdrawal.getRequestCode() : withdrawal.getId()));
        tx.setDestinationBankCode(withdrawal.getBankCode());
        tx.setDestinationBankName(withdrawal.getBankName());
        tx.setDestinationAccountNumber(withdrawal.getAccountNumber());
        tx.setDestinationAccountHolder(withdrawal.getAccountHolderName());

        if (withdrawal.getUser() != null) {
            tx.setRelatedUserId(withdrawal.getUser().getId());
            tx.setRelatedUserName(resolveDisplayName(withdrawal.getUser()));
            tx.setRelatedUserRole(resolvePrimaryRole(withdrawal.getUser()));
        }
        tx.setAcceptedByStaffId(withdrawal.getAcceptedBy() != null ? withdrawal.getAcceptedBy().getId() : null);
        tx.setEvidenceUploadedByStaffId(
                withdrawal.getEvidenceUploadedBy() != null ? withdrawal.getEvidenceUploadedBy().getId() : null);
        tx.setConfirmedByStaffId(confirmedByStaffId);
        tx.setEvidenceUrl(withdrawal.getEvidenceUrl());
        tx.setTransferStatus(FundTransferStatus.RECORDED);
        tx.setTransactionStatus(FundTransactionStatus.RECORDED);
        Instant transferredAt = withdrawal.getTransferredAt() != null ? withdrawal.getTransferredAt() : now;
        tx.setTransferredAt(transferredAt);
        tx.setOccurredAt(transferredAt);

        FundSourceTransaction saved = transactionRepository.save(tx);

        String historyReason = sourceAccount != null
                ? "Ghi nhận chuyển khoản rút tiền từ tài khoản nguồn " + sourceAccount.getInternalCode()
                : "Ghi nhận chuyển khoản rút tiền (hệ thống chưa cấu hình tài khoản nguồn chi trả)";
        saveTransactionHistory(
                saved.getId(),
                null,
                saved.getReconciliationStatus(),
                "RECORDED_FROM_WITHDRAWAL",
                historyReason,
                confirmedByStaffId,
                "STAFF"
        );

        return toTransactionResponse(saved, Map.of(), false, List.of());
    }

    @Override
    @Transactional
    public FundSourceTransactionResponse recordSePayInflow(Long sepayTransactionId,
                                                           String depositCode,
                                                           BigDecimal amount,
                                                           String receivingAccountNumber,
                                                           String bankReference,
                                                           Instant occurredAt,
                                                           UUID depositRequestId,
                                                           UUID orderId,
                                                           UUID relatedUserId,
                                                           String relatedUserName,
                                                           String relatedUserRole) {
        if (sepayTransactionId == null) {
            throw new BadRequestException("Mã giao dịch SePay không hợp lệ");
        }

        var existing = transactionRepository.findBySepayTransactionIdAndTransactionStatusNot(
                sepayTransactionId, FundTransactionStatus.CANCELLED);
        if (existing.isPresent()) {
            return toTransactionResponse(existing.get(), Map.of(), false, List.of());
        }

        Instant effectiveOccurredAt = occurredAt != null ? occurredAt : Instant.now();
        String normalizedAccount = FinanceFormatUtils.trimToNull(receivingAccountNumber);
        if (normalizedAccount != null) {
            ensureSePaySourceAccountIfAbsent(normalizedAccount);
        }
        PlatformFundSourceAccount matchedAccount = normalizedAccount == null
                ? null
                : accountRepository.findFirstByAccountNumberAndStatusOrderByCreatedAtAsc(
                        normalizedAccount, FundSourceAccountStatus.ACTIVE).orElse(null);

        boolean isOrderPayment = orderId != null;
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setTransactionCode(generateTransactionCode(effectiveOccurredAt));
        if (matchedAccount != null) {
            tx.setSourceAccountId(matchedAccount.getId());
            tx.setSourceAccountCodeSnapshot(matchedAccount.getInternalCode());
            tx.setSourceBankNameSnapshot(matchedAccount.getBankName());
            tx.setSourceAccountNumberMasked(FinanceFormatUtils.maskAccountNumber(matchedAccount.getAccountNumber()));
            tx.setSourceAccountHolderSnapshot(matchedAccount.getAccountHolderName());
        } else {
            tx.setSourceAccountId(null);
            tx.setSourceAccountCodeSnapshot("NOT_RECORDED");
            tx.setSourceBankNameSnapshot("SePay / NOT_RECORDED");
            tx.setSourceAccountNumberMasked(FinanceFormatUtils.maskAccountNumber(normalizedAccount));
        }

        tx.setDirection(FundFlowDirection.INFLOW);
        tx.setTransactionType(isOrderPayment
                ? FundSourceTransactionType.ORDER_BANK_PAYMENT
                : FundSourceTransactionType.USER_DEPOSIT);
        tx.setReferenceType(isOrderPayment ? "ORDER" : "DEPOSIT_REQUEST");
        tx.setReferenceId(isOrderPayment ? orderId : depositRequestId);
        tx.setReferenceCode(FinanceFormatUtils.trimToNull(depositCode));
        tx.setSepayTransactionId(sepayTransactionId);
        tx.setDepositRequestId(depositRequestId);
        tx.setOrderId(orderId);
        tx.setAmount(FinanceFormatUtils.scaleMoney(amount));
        tx.setCurrency("VND");

        String normalizedBankRef = FinanceFormatUtils.trimToNull(bankReference);
        tx.setExternalBankReference(normalizedBankRef != null ? normalizedBankRef : "SEPAY-" + sepayTransactionId);
        tx.setTransferDescription(isOrderPayment
                ? "Nhận chuyển khoản SePay thanh toán đơn hàng (" + depositCode + ")"
                : "Nhận chuyển khoản SePay nạp ví (" + depositCode + ")");
        tx.setRelatedUserId(relatedUserId);
        tx.setRelatedUserName(FinanceFormatUtils.trimToNull(relatedUserName));
        tx.setRelatedUserRole(FinanceFormatUtils.trimToNull(relatedUserRole));
        tx.setTransferStatus(FundTransferStatus.RECORDED);
        tx.setTransactionStatus(FundTransactionStatus.RECORDED);
        tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        tx.setOccurredAt(effectiveOccurredAt);
        tx.setTransferredAt(effectiveOccurredAt);

        FundSourceTransaction saved = transactionRepository.save(tx);
        String historyReason = matchedAccount != null
                ? "Tự động ghi nhận dòng tiền vào từ SePay vào tài khoản nguồn " + matchedAccount.getInternalCode()
                : "Tự động ghi nhận dòng tiền vào từ SePay (chưa khớp tài khoản nguồn ACTIVE)";
        saveTransactionHistory(
                saved.getId(),
                null,
                saved.getReconciliationStatus(),
                "RECORDED_FROM_SEPAY",
                historyReason,
                relatedUserId,
                "SYSTEM"
        );
        return toTransactionResponse(saved, Map.of(), false, List.of());
    }

    @Override
    @Transactional
    public FundSourceTransactionResponse recordLalamoveOutflow(UUID lalamovePaymentId,
                                                               String paymentCode,
                                                               FundSourceTransactionType transactionType,
                                                               UUID sourceAccountId,
                                                               BigDecimal amount,
                                                               String externalBankReference,
                                                               String description,
                                                               String evidenceUrl,
                                                               Instant paymentDate,
                                                               UUID shipmentId,
                                                               UUID orderId,
                                                               UUID actorId) {
        return recordLalamoveOutflow(
                lalamovePaymentId,
                paymentCode,
                transactionType,
                sourceAccountId,
                amount,
                externalBankReference,
                description,
                evidenceUrl,
                paymentDate,
                shipmentId,
                orderId,
                actorId,
                FundReconciliationStatus.PENDING_RECONCILIATION
        );
    }

    @Override
    @Transactional
    public FundSourceTransactionResponse recordLalamoveOutflow(UUID lalamovePaymentId,
                                                               String paymentCode,
                                                               FundSourceTransactionType transactionType,
                                                               UUID sourceAccountId,
                                                               BigDecimal amount,
                                                               String externalBankReference,
                                                               String description,
                                                               String evidenceUrl,
                                                               Instant paymentDate,
                                                               UUID shipmentId,
                                                               UUID orderId,
                                                               UUID actorId,
                                                               FundReconciliationStatus initialReconciliationStatus) {
        if (lalamovePaymentId == null || sourceAccountId == null) {
            throw new BadRequestException("Thông tin thanh toán Lalamove không hợp lệ");
        }
        PlatformFundSourceAccount sourceAccount = accountRepository.findById(sourceAccountId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nguồn chi trả với mã: " + sourceAccountId));
        if (sourceAccount.getStatus() != FundSourceAccountStatus.ACTIVE) {
            throw new BadRequestException("Tài khoản nguồn đang tạm ngưng hoạt động, không thể dùng để chi trả Lalamove");
        }
        if (sourceAccount.getPurpose() != FundSourcePurpose.OUTFLOW_ONLY
                && sourceAccount.getPurpose() != FundSourcePurpose.BOTH
                && sourceAccount.getPurpose() != FundSourcePurpose.OPERATING_RESERVE) {
            throw new BadRequestException("Tài khoản nguồn này chỉ dùng để nhận tiền, không thể chi trả Lalamove");
        }

        String normalizedRef = FinanceFormatUtils.trimToNull(externalBankReference);
        if (normalizedRef != null && transactionRepository
                .existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNot(
                        sourceAccount.getId(), normalizedRef, FundTransactionStatus.CANCELLED)) {
            throw new ConflictException("Mã tham chiếu giao dịch ngân hàng đã tồn tại trên tài khoản nguồn này");
        }

        Instant effectiveOccurredAt = paymentDate != null ? paymentDate : Instant.now();
        FundReconciliationStatus effectiveReconciliationStatus = initialReconciliationStatus != null
                ? initialReconciliationStatus
                : FundReconciliationStatus.PENDING_RECONCILIATION;
        FundSourceTransaction tx = new FundSourceTransaction();
        tx.setTransactionCode(generateTransactionCode(effectiveOccurredAt));
        tx.setSourceAccountId(sourceAccount.getId());
        tx.setSourceAccountCodeSnapshot(sourceAccount.getInternalCode());
        tx.setSourceBankNameSnapshot(sourceAccount.getBankName());
        tx.setSourceAccountNumberMasked(FinanceFormatUtils.maskAccountNumber(sourceAccount.getAccountNumber()));
        tx.setSourceAccountHolderSnapshot(sourceAccount.getAccountHolderName());
        tx.setDirection(FundFlowDirection.OUTFLOW);
        tx.setTransactionType(transactionType != null ? transactionType : FundSourceTransactionType.LALAMOVE_PAYMENT);
        tx.setReferenceType("LALAMOVE_PAYMENT");
        tx.setReferenceId(lalamovePaymentId);
        tx.setReferenceCode(FinanceFormatUtils.trimToNull(paymentCode));
        tx.setLalamovePaymentId(lalamovePaymentId);
        tx.setShipmentId(shipmentId);
        tx.setOrderId(orderId);
        tx.setAmount(FinanceFormatUtils.scaleMoney(amount));
        tx.setCurrency("VND");
        tx.setExternalBankReference(normalizedRef);
        tx.setTransferDescription(FinanceFormatUtils.trimToNull(description) != null
                ? FinanceFormatUtils.trimToNull(description)
                : "Chi trả vận chuyển Lalamove (" + paymentCode + ")");
        tx.setDestinationBankName("LALAMOVE");
        tx.setConfirmedByStaffId(actorId);
        tx.setEvidenceUrl(FinanceFormatUtils.trimToNull(evidenceUrl));
        tx.setTransferStatus(FundTransferStatus.RECORDED);
        tx.setTransactionStatus(FundTransactionStatus.RECORDED);
        tx.setReconciliationStatus(effectiveReconciliationStatus);
        if (effectiveReconciliationStatus == FundReconciliationStatus.RECONCILED) {
            tx.setReconciledAt(effectiveOccurredAt);
        }
        tx.setOccurredAt(effectiveOccurredAt);
        tx.setTransferredAt(effectiveOccurredAt);

        FundSourceTransaction saved = transactionRepository.save(tx);
        saveTransactionHistory(
                saved.getId(),
                null,
                saved.getReconciliationStatus(),
                "RECORDED_FROM_LALAMOVE_PAYMENT",
                "Ghi nhận chi trả Lalamove " + paymentCode + " từ tài khoản nguồn " + sourceAccount.getInternalCode(),
                actorId,
                actorId != null ? "ADMIN" : "SYSTEM"
        );
        return toTransactionResponse(saved, Map.of(), false, List.of());
    }

    @Override
    @Transactional
    public void cancelLalamoveOutflow(UUID lalamovePaymentId, UUID actorId, String reason) {
        if (lalamovePaymentId == null) {
            return;
        }
        var existingOpt = transactionRepository.findByLalamovePaymentIdAndTransactionStatusNot(
                lalamovePaymentId, FundTransactionStatus.CANCELLED);
        if (existingOpt.isEmpty()) {
            return;
        }
        FundSourceTransaction tx = existingOpt.get();
        FundReconciliationStatus oldStatus = tx.getReconciliationStatus();
        tx.setTransactionStatus(FundTransactionStatus.CANCELLED);
        tx.setReconciliationStatus(FundReconciliationStatus.REVERSED);
        tx.setTransferStatus(FundTransferStatus.REVERSED);
        transactionRepository.save(tx);

        String effectiveReason = FinanceFormatUtils.trimToNull(reason);
        if (effectiveReason == null) {
            effectiveReason = "Hủy chứng từ thanh toán Lalamove";
        }
        saveTransactionHistory(
                tx.getId(),
                oldStatus,
                FundReconciliationStatus.REVERSED,
                "LALAMOVE_PAYMENT_CANCELLED",
                effectiveReason,
                actorId,
                "ADMIN"
        );
    }

    @Override
    @Transactional
    public void markWithdrawalRefundedToWallet(UUID withdrawalId, UUID actorId, String reason) {
        if (withdrawalId == null) {
            return;
        }
        var existingOpt = transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawalId, FundTransactionStatus.CANCELLED);
        if (existingOpt.isEmpty()) {
            return;
        }
        FundSourceTransaction tx = existingOpt.get();
        FundReconciliationStatus oldStatus = tx.getReconciliationStatus();
        tx.setReconciliationStatus(FundReconciliationStatus.UNDER_REVIEW);
        transactionRepository.save(tx);

        String effectiveReason = FinanceFormatUtils.trimToNull(reason);
        if (effectiveReason == null) {
            effectiveReason = "Lệnh rút tiền đã hoàn tiền về ví qua xử lý khiếu nại; cần Admin đối chiếu lại sao kê ngân hàng";
        }
        saveTransactionHistory(
                tx.getId(),
                oldStatus,
                FundReconciliationStatus.UNDER_REVIEW,
                "WITHDRAWAL_REFUNDED_TO_WALLET",
                effectiveReason,
                actorId,
                "STAFF"
        );
    }

    @Override
    @Transactional
    public void cancelWithdrawalTransferForRetry(UUID withdrawalId, UUID actorId, String reason) {
        if (withdrawalId == null) {
            return;
        }
        var existingOpt = transactionRepository.findByWithdrawalIdAndTransactionStatusNot(
                withdrawalId, FundTransactionStatus.CANCELLED);
        if (existingOpt.isEmpty()) {
            return;
        }
        FundSourceTransaction tx = existingOpt.get();
        FundReconciliationStatus oldStatus = tx.getReconciliationStatus();
        tx.setTransactionStatus(FundTransactionStatus.CANCELLED);
        tx.setReconciliationStatus(FundReconciliationStatus.REVERSED);
        tx.setTransferStatus(FundTransferStatus.REVERSED);
        transactionRepository.save(tx);

        String effectiveReason = FinanceFormatUtils.trimToNull(reason);
        if (effectiveReason == null) {
            effectiveReason = "Hủy bút toán chi trả cũ để thực hiện chuyển khoản lại theo kết quả xử lý khiếu nại";
        }
        saveTransactionHistory(
                tx.getId(),
                oldStatus,
                FundReconciliationStatus.REVERSED,
                "WITHDRAWAL_RETRY_CANCELLED",
                effectiveReason,
                actorId,
                "STAFF"
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, FundSourceTransactionResponse> getFundTransactionSummariesByWithdrawalIds(Collection<UUID> withdrawalIds) {
        if (withdrawalIds == null || withdrawalIds.isEmpty()) {
            return Map.of();
        }
        List<FundSourceTransaction> rows = transactionRepository.findByWithdrawalIdInAndTransactionStatusNot(
                withdrawalIds, FundTransactionStatus.CANCELLED);
        Map<UUID, FundSourceTransactionResponse> result = new HashMap<>();
        for (FundSourceTransaction row : rows) {
            if (row.getWithdrawalId() != null) {
                result.putIfAbsent(row.getWithdrawalId(), toTransactionResponse(row, Map.of(), false, List.of()));
            }
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public FundFlowSummaryResponse getFundFlowSummary(Instant from, Instant to) {
        Instant effectiveFrom = from != null ? from : Instant.EPOCH;
        Instant effectiveTo = to != null ? to : MAX_INSTANT;
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BadRequestException("Thời gian bắt đầu không được sau thời gian kết thúc");
        }

        BigDecimal sepayDepositInflow = FinanceFormatUtils.scaleMoney(
                sePayTransferReceiptRepository.sumAmountInRange(effectiveFrom, effectiveTo));
        BigDecimal actualBankInflow = FinanceFormatUtils.scaleMoney(transactionRepository.sumAmountByDirectionInRange(
                FundFlowDirection.INFLOW, FundTransactionStatus.CANCELLED, FundReconciliationStatus.REVERSED,
                effectiveFrom, effectiveTo));
        BigDecimal userDepositInflow = FinanceFormatUtils.scaleMoney(transactionRepository.sumAmountByDirectionAndTypeInRange(
                FundFlowDirection.INFLOW,
                FundSourceTransactionType.USER_DEPOSIT,
                FundTransactionStatus.CANCELLED,
                FundReconciliationStatus.REVERSED,
                effectiveFrom,
                effectiveTo));
        BigDecimal orderBankPaymentInflow = FinanceFormatUtils.scaleMoney(transactionRepository.sumAmountByDirectionAndTypeInRange(
                FundFlowDirection.INFLOW,
                FundSourceTransactionType.ORDER_BANK_PAYMENT,
                FundTransactionStatus.CANCELLED,
                FundReconciliationStatus.REVERSED,
                effectiveFrom,
                effectiveTo));

        BigDecimal actualBankOutflow = FinanceFormatUtils.scaleMoney(transactionRepository.sumAmountByDirectionInRange(
                FundFlowDirection.OUTFLOW, FundTransactionStatus.CANCELLED, FundReconciliationStatus.REVERSED,
                effectiveFrom, effectiveTo));
        BigDecimal withdrawalOutflowTotal = FinanceFormatUtils.scaleMoney(transactionRepository.sumAmountByDirectionAndTypeInRange(
                FundFlowDirection.OUTFLOW,
                FundSourceTransactionType.USER_WITHDRAWAL,
                FundTransactionStatus.CANCELLED,
                FundReconciliationStatus.REVERSED,
                effectiveFrom,
                effectiveTo));
        BigDecimal lalamoveOutflow = FinanceFormatUtils.scaleMoney(transactionRepository.sumAmountByTypesInRange(
                FundFlowDirection.OUTFLOW,
                List.of(FundSourceTransactionType.LALAMOVE_PAYMENT, FundSourceTransactionType.LALAMOVE_TOPUP),
                FundTransactionStatus.CANCELLED,
                FundReconciliationStatus.REVERSED,
                effectiveFrom,
                effectiveTo));
        BigDecimal netBankFlow = FinanceFormatUtils.scaleMoney(actualBankInflow.subtract(actualBankOutflow));

        BigDecimal pendingWithdrawalLiability = FinanceFormatUtils.scaleMoney(walletWithdrawalRepository.sumPendingLiability());
        BigDecimal userWalletAvailableTotal = FinanceFormatUtils.scaleMoney(userWalletRepository.sumAvailableBalance());
        BigDecimal userWalletReservedTotal = FinanceFormatUtils.scaleMoney(userWalletRepository.sumReservedBalance());
        BigDecimal totalSellerReturnShippingDebt = FinanceFormatUtils.scaleMoney(returnShippingFeeRepository.sumAllOutstandingDebt());
        BigDecimal totalUnfundedExpense = FinanceFormatUtils.scaleMoney(systemWalletTransactionRepository.sumTotalUnfundedExpense());

        SystemWallet systemWallet = systemWalletRepository.findById(SystemWallet.MAIN).orElse(null);
        BigDecimal heldBalance = systemWallet != null ? FinanceFormatUtils.scaleMoney(systemWallet.getHeldBalance()) : ZERO;
        BigDecimal shippingBalance = systemWallet != null ? FinanceFormatUtils.scaleMoney(systemWallet.getShippingBalance()) : ZERO;
        BigDecimal revenueBalance = systemWallet != null ? FinanceFormatUtils.scaleMoney(systemWallet.getRevenueBalance()) : ZERO;

        long pendingReconciliationCount = transactionRepository.countByReconciliationStatusInRange(
                FundReconciliationStatus.PENDING_RECONCILIATION, FundTransactionStatus.CANCELLED, effectiveFrom, effectiveTo);
        long notRecordedSourceCount = transactionRepository.countByReconciliationStatusInRange(
                FundReconciliationStatus.NOT_RECORDED, FundTransactionStatus.CANCELLED, effectiveFrom, effectiveTo);
        long reconciledCount = transactionRepository.countByReconciliationStatusInRange(
                FundReconciliationStatus.RECONCILED, FundTransactionStatus.CANCELLED, effectiveFrom, effectiveTo);
        long mismatchCount = transactionRepository.countByReconciliationStatusInRange(
                FundReconciliationStatus.MISMATCH, FundTransactionStatus.CANCELLED, effectiveFrom, effectiveTo);
        long underReviewCount = transactionRepository.countByReconciliationStatusInRange(
                FundReconciliationStatus.UNDER_REVIEW, FundTransactionStatus.CANCELLED, effectiveFrom, effectiveTo);
        long reversedCount = transactionRepository.countByReconciliationStatusInRange(
                FundReconciliationStatus.REVERSED, FundTransactionStatus.CANCELLED, effectiveFrom, effectiveTo);
        long totalRecordedOutflowTransactions = transactionRepository.countByDirectionInRange(
                FundFlowDirection.OUTFLOW, FundTransactionStatus.CANCELLED, FundReconciliationStatus.REVERSED,
                effectiveFrom, effectiveTo);

        return new FundFlowSummaryResponse(
                actualBankInflow,
                sepayDepositInflow,
                actualBankOutflow,
                withdrawalOutflowTotal,
                pendingWithdrawalLiability,
                userWalletAvailableTotal,
                userWalletReservedTotal,
                heldBalance,
                shippingBalance,
                revenueBalance,
                pendingReconciliationCount,
                notRecordedSourceCount,
                reconciledCount,
                mismatchCount,
                underReviewCount,
                reversedCount,
                totalRecordedOutflowTransactions,
                false,
                netBankFlow,
                withdrawalOutflowTotal,
                lalamoveOutflow,
                userDepositInflow,
                orderBankPaymentInflow,
                totalSellerReturnShippingDebt,
                totalUnfundedExpense
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<FundSourceTransactionResponse> getFundFlowTransactions(String q,
                                                                       FundFlowDirection direction,
                                                                       FundSourceTransactionType transactionType,
                                                                       UUID sourceAccountId,
                                                                       UUID staffId,
                                                                       String relatedRole,
                                                                       FundReconciliationStatus reconciliationStatus,
                                                                       UUID orderId,
                                                                       UUID shipmentId,
                                                                       UUID withdrawalId,
                                                                       String bankName,
                                                                       Instant from,
                                                                       Instant to,
                                                                       Pageable pageable) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("Thời gian bắt đầu không được sau thời gian kết thúc");
        }

        boolean applyDefaultOccurredSort = !pageable.getSort().isSorted();
        Pageable effectivePageable = applyDefaultOccurredSort
                ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize())
                : pageable;

        Specification<FundSourceTransaction> spec = buildTransactionFilterSpec(
                q, direction, transactionType, sourceAccountId, staffId, relatedRole,
                reconciliationStatus, orderId, shipmentId, withdrawalId, bankName,
                from, to, applyDefaultOccurredSort);

        Page<FundSourceTransaction> page = transactionRepository.findAll(spec, effectivePageable);
        if (page.isEmpty()) {
            return Page.empty(effectivePageable);
        }

        Set<UUID> userIds = collectUserIds(page.getContent());
        Map<UUID, String> userNames = resolveUserNames(userIds);

        return page.map(tx -> toTransactionResponse(tx, userNames, false, List.of()));
    }

    @Override
    @Transactional(readOnly = true)
    public FundSourceTransactionResponse getFundFlowTransactionDetail(UUID id) {
        FundSourceTransaction tx = transactionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch dòng tiền với mã: " + id));
        return toDetailedTransactionResponse(tx);
    }

    @Override
    @Transactional(readOnly = true)
    public FundSourceTransactionResponse getFundFlowTransactionByWithdrawalId(UUID withdrawalId) {
        FundSourceTransaction tx = transactionRepository
                .findByWithdrawalIdAndTransactionStatusNot(withdrawalId, FundTransactionStatus.CANCELLED)
                .orElseThrow(() -> new NotFoundException("Chưa có bản ghi dòng tiền nguồn cho yêu cầu rút tiền: " + withdrawalId));
        return toDetailedTransactionResponse(tx);
    }

    @Override
    @Transactional
    public FundSourceTransactionResponse updateReconciliationStatus(UUID id,
                                                                    FundReconciliationUpdateRequest request,
                                                                    UUID adminId) {
        FundSourceTransaction tx = transactionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch dòng tiền với mã: " + id));

        FundReconciliationStatus oldStatus = tx.getReconciliationStatus();
        FundReconciliationStatus newStatus = request.reconciliationStatus();
        String reason = FinanceFormatUtils.trimToNull(request.reason());
        String note = FinanceFormatUtils.trimToNull(request.note());

        validateReconciliationTransition(tx, oldStatus, newStatus, reason);

        String updatedBankRef = FinanceFormatUtils.trimToNull(request.externalBankReference());
        if (updatedBankRef != null && !updatedBankRef.equalsIgnoreCase(tx.getExternalBankReference())) {
            if (tx.getSourceAccountId() != null && transactionRepository
                    .existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNotAndIdNot(
                            tx.getSourceAccountId(), updatedBankRef, FundTransactionStatus.CANCELLED, tx.getId())) {
                throw new ConflictException("Mã tham chiếu giao dịch ngân hàng đã tồn tại trên tài khoản nguồn này");
            }
            tx.setExternalBankReference(updatedBankRef);
        }

        tx.setReconciliationStatus(newStatus);
        tx.setReconciledBy(adminId);
        tx.setReconciledAt(Instant.now());
        if (note != null) {
            tx.setReconciliationNote(note);
        } else if (reason != null) {
            tx.setReconciliationNote(reason);
        }
        if (newStatus == FundReconciliationStatus.REVERSED) {
            tx.setTransferStatus(FundTransferStatus.REVERSED);
        }

        FundSourceTransaction saved = transactionRepository.save(tx);

        if (saved.getLalamovePaymentId() != null) {
            lalamovePaymentRepository.findByIdForUpdate(saved.getLalamovePaymentId()).ifPresent(lp -> {
                lp.setReconciliationStatus(newStatus);
                if (newStatus == FundReconciliationStatus.REVERSED) {
                    lp.setStatus("REVERSED");
                }
                lalamovePaymentRepository.save(lp);
            });
        }

        String historyReason = reason != null ? reason : (note != null ? note : "Admin cập nhật đối soát thủ công");
        saveTransactionHistory(
                saved.getId(),
                oldStatus,
                newStatus,
                "RECONCILIATION_UPDATED",
                historyReason,
                adminId,
                "ADMIN"
        );

        return toDetailedTransactionResponse(saved);
    }

    @Override
    @Transactional
    public FundSourceTransactionResponse assignSourceAccountToTransaction(UUID id,
                                                                          FundSourceAssignAccountRequest request,
                                                                          UUID adminId) {
        FundSourceTransaction tx = transactionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch dòng tiền với mã: " + id));

        if (tx.getTransactionStatus() == FundTransactionStatus.CANCELLED) {
            throw new BadRequestException("Không thể gán tài khoản nguồn cho giao dịch đã hủy");
        }
        if (tx.getSourceAccountId() != null) {
            throw new ConflictException("Giao dịch này đã được gắn tài khoản nguồn (" + tx.getSourceAccountCodeSnapshot() + ")");
        }

        String reason = FinanceFormatUtils.trimToNull(request.reason());
        if (reason == null || reason.length() < 3) {
            throw new BadRequestException("Vui lòng nhập lý do gán tài khoản nguồn (tối thiểu 3 ký tự)");
        }

        PlatformFundSourceAccount sourceAccount = accountRepository.findById(request.sourceAccountId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nguồn với mã: " + request.sourceAccountId()));

        if (tx.getDirection() == FundFlowDirection.OUTFLOW
                && sourceAccount.getPurpose() == FundSourcePurpose.INFLOW_ONLY) {
            throw new BadRequestException("Tài khoản nguồn chỉ dùng để nhận tiền, không thể gán cho giao dịch tiền ra");
        }
        if (tx.getDirection() == FundFlowDirection.INFLOW
                && sourceAccount.getPurpose() == FundSourcePurpose.OUTFLOW_ONLY) {
            throw new BadRequestException("Tài khoản nguồn chỉ dùng để chi trả, không thể gán cho giao dịch tiền vào");
        }

        String updatedBankRef = FinanceFormatUtils.trimToNull(request.externalBankReference());
        String effectiveBankRef = updatedBankRef != null ? updatedBankRef : FinanceFormatUtils.trimToNull(tx.getExternalBankReference());
        if (effectiveBankRef != null && transactionRepository
                .existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNotAndIdNot(
                        sourceAccount.getId(), effectiveBankRef, FundTransactionStatus.CANCELLED, tx.getId())) {
            throw new ConflictException("Mã tham chiếu giao dịch ngân hàng đã tồn tại trên tài khoản nguồn này");
        }

        FundReconciliationStatus oldStatus = tx.getReconciliationStatus();
        tx.setSourceAccountId(sourceAccount.getId());
        tx.setSourceAccountCodeSnapshot(sourceAccount.getInternalCode());
        tx.setSourceBankNameSnapshot(sourceAccount.getBankName());
        tx.setSourceAccountNumberMasked(FinanceFormatUtils.maskAccountNumber(sourceAccount.getAccountNumber()));
        tx.setSourceAccountHolderSnapshot(sourceAccount.getAccountHolderName());
        if (updatedBankRef != null) {
            tx.setExternalBankReference(updatedBankRef);
        }
        if (oldStatus == FundReconciliationStatus.NOT_RECORDED) {
            tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        }

        FundSourceTransaction saved = transactionRepository.save(tx);

        if (saved.getWithdrawalId() != null) {
            walletWithdrawalRepository.findById(saved.getWithdrawalId()).ifPresent(withdrawal -> {
                withdrawal.setSourceAccountId(sourceAccount.getId());
                if (updatedBankRef != null && FinanceFormatUtils.trimToNull(withdrawal.getBankTransactionRef()) == null) {
                    withdrawal.setBankTransactionRef(updatedBankRef);
                }
                walletWithdrawalRepository.save(withdrawal);
            });
        }

        String historyReason = "Gán tài khoản nguồn " + sourceAccount.getInternalCode() + ": " + reason;
        saveTransactionHistory(
                saved.getId(),
                oldStatus,
                saved.getReconciliationStatus(),
                "SOURCE_ACCOUNT_ASSIGNED",
                historyReason,
                adminId,
                "ADMIN"
        );

        return toDetailedTransactionResponse(saved);
    }

    @Override
    @Transactional
    public void ensureDefaultSePaySourceAccountAndBackfill() {
        String configuredAccountNumber = FinanceFormatUtils.trimToNull(sepayBankAccountNumber);
        if (configuredAccountNumber == null) {
            return;
        }
        PlatformFundSourceAccount sepayAccount = ensureSePaySourceAccountIfAbsent(configuredAccountNumber);
        if (sepayAccount == null || sepayAccount.getStatus() != FundSourceAccountStatus.ACTIVE) {
            return;
        }
        backfillUnmatchedSePayInflows(sepayAccount);
    }

    private PlatformFundSourceAccount ensureSePaySourceAccountIfAbsent(String candidateAccountNumber) {
        String configuredAccountNumber = FinanceFormatUtils.trimToNull(sepayBankAccountNumber);
        String targetAccountNumber = FinanceFormatUtils.trimToNull(candidateAccountNumber);
        if (configuredAccountNumber == null || targetAccountNumber == null) {
            return null;
        }
        if (!configuredAccountNumber.equalsIgnoreCase(targetAccountNumber)) {
            return null;
        }

        // Respect existing admin-managed record (even if INACTIVE or allowStaffWithdrawal=false)
        var existing = accountRepository.findFirstByAccountNumberOrderByCreatedAtAsc(configuredAccountNumber);
        if (existing.isPresent()) {
            return existing.get();
        }

        String rawBankName = FinanceFormatUtils.trimToNull(sepayBankName);
        String bankCode = normalizeCode(rawBankName != null ? rawBankName : "SEPAY");
        String displayBankName = resolveSePayBankDisplayName(rawBankName);
        String holderName = FinanceFormatUtils.trimToNull(sepayBankAccountName);
        String normalizedHolder = holderName != null ? holderName.toUpperCase(Locale.ROOT) : "SECONDLIFE SEPAY";

        String internalCode = resolveAvailableInternalCode(DEFAULT_SEPAY_INTERNAL_CODE);

        PlatformFundSourceAccount account = new PlatformFundSourceAccount();
        account.setInternalCode(internalCode);
        account.setBankCode(bankCode);
        account.setBankName(displayBankName);
        account.setAccountHolderName(normalizedHolder);
        account.setAccountNumber(configuredAccountNumber);
        account.setAccountType(FundSourceAccountType.PAYOUT);
        account.setPurpose(FundSourcePurpose.BOTH);
        account.setAllowStaffWithdrawal(true);
        account.setStatus(FundSourceAccountStatus.ACTIVE);
        account.setNote("Tài khoản ngân hàng SePay mặc định tự động khởi tạo từ cấu hình hệ thống (nhận tiền nạp/đơn hàng và chi trả rút tiền thủ công).");

        PlatformFundSourceAccount saved = accountRepository.save(account);
        String summary = String.format(
                "Hệ thống tự động khởi tạo tài khoản nguồn SePay %s (%s - %s), mục đích=BOTH, cho phép Staff rút tiền=true",
                saved.getInternalCode(),
                saved.getBankCode(),
                FinanceFormatUtils.maskAccountNumber(saved.getAccountNumber())
        );
        saveAccountAudit(saved.getId(), "CREATE", null, saved.getStatus(), summary,
                "Tự động khởi tạo từ cấu hình SePay (.env)", null);
        log.info("Auto-initialized default SePay fund source account {} ({})",
                saved.getInternalCode(), FinanceFormatUtils.maskAccountNumber(saved.getAccountNumber()));
        return saved;
    }

    private void backfillUnmatchedSePayInflows(PlatformFundSourceAccount sepayAccount) {
        List<FundSourceTransaction> unmatched = transactionRepository
                .findBySourceAccountIdIsNullAndDirectionAndTransactionTypeInAndTransactionStatusNot(
                        FundFlowDirection.INFLOW,
                        List.of(FundSourceTransactionType.USER_DEPOSIT, FundSourceTransactionType.ORDER_BANK_PAYMENT),
                        FundTransactionStatus.CANCELLED
                );
        if (unmatched.isEmpty()) {
            return;
        }
        String expectedMasked = FinanceFormatUtils.maskAccountNumber(sepayAccount.getAccountNumber());
        int updatedCount = 0;
        for (FundSourceTransaction tx : unmatched) {
            if (tx.getSepayTransactionId() == null) {
                continue;
            }
            String txMasked = FinanceFormatUtils.trimToNull(tx.getSourceAccountNumberMasked());
            if (txMasked != null && expectedMasked != null && !txMasked.equals(expectedMasked)) {
                continue;
            }
            String ref = FinanceFormatUtils.trimToNull(tx.getExternalBankReference());
            if (ref != null && transactionRepository
                    .existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNotAndIdNot(
                            sepayAccount.getId(), ref, FundTransactionStatus.CANCELLED, tx.getId())) {
                continue;
            }
            FundReconciliationStatus oldStatus = tx.getReconciliationStatus();
            tx.setSourceAccountId(sepayAccount.getId());
            tx.setSourceAccountCodeSnapshot(sepayAccount.getInternalCode());
            tx.setSourceBankNameSnapshot(sepayAccount.getBankName());
            tx.setSourceAccountNumberMasked(expectedMasked);
            tx.setSourceAccountHolderSnapshot(sepayAccount.getAccountHolderName());
            if (oldStatus == FundReconciliationStatus.NOT_RECORDED) {
                tx.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
            }
            transactionRepository.save(tx);
            saveTransactionHistory(
                    tx.getId(),
                    oldStatus,
                    tx.getReconciliationStatus(),
                    "BACKFILLED_SEPAY_SOURCE",
                    "Tự động liên kết giao dịch SePay cũ về tài khoản nguồn mặc định " + sepayAccount.getInternalCode(),
                    null,
                    "SYSTEM"
            );
            updatedCount++;
        }
        if (updatedCount > 0) {
            log.info("Backfilled {} historical SePay inflow transaction(s) to default fund source {}",
                    updatedCount, sepayAccount.getInternalCode());
        }
    }

    private String resolveAvailableInternalCode(String baseCode) {
        if (!accountRepository.existsByInternalCodeIgnoreCase(baseCode)) {
            return baseCode;
        }
        for (int i = 2; i <= 50; i++) {
            String candidate = baseCode + "-" + i;
            if (!accountRepository.existsByInternalCodeIgnoreCase(candidate)) {
                return candidate;
            }
        }
        return baseCode + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String resolveSePayBankDisplayName(String rawBankName) {
        if (rawBankName == null) {
            return "Ngân hàng SePay";
        }
        return switch (rawBankName.trim().toUpperCase(Locale.ROOT)) {
            case "MB", "MBBANK" -> "MB Bank";
            case "VCB", "VIETCOMBANK" -> "Vietcombank";
            case "TCB", "TECHCOMBANK" -> "Techcombank";
            case "ACB" -> "ACB";
            case "BIDV" -> "BIDV";
            case "VTB", "VIETINBANK" -> "VietinBank";
            case "VPB", "VPBANK" -> "VPBank";
            case "TPB", "TPBANK" -> "TPBank";
            default -> rawBankName.trim();
        };
    }

    @Override
    @Transactional(readOnly = true)
    public TransactionFlowTraceResponse getTransactionTrace(UUID transactionId) {
        FundSourceTransaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch dòng tiền với mã: " + transactionId));

        if (tx.getOrderId() != null) {
            return buildOrderTrace(tx.getOrderId(), tx.getId(), tx.getTransactionCode());
        }
        if (tx.getTransactionType() == FundSourceTransactionType.USER_WITHDRAWAL || tx.getWithdrawalId() != null) {
            return buildWithdrawalTrace(tx);
        }
        if (tx.getDepositRequestId() != null) {
            return buildDepositTrace(tx);
        }
        if (tx.getLalamovePaymentId() != null || tx.getShipmentId() != null) {
            return buildLalamoveTrace(tx);
        }
        return buildSingleTransactionTrace(tx);
    }

    @Override
    @Transactional(readOnly = true)
    public TransactionFlowTraceResponse getOrderFinancialTrace(UUID orderId) {
        return buildOrderTrace(orderId, null, null);
    }

    private TransactionFlowTraceResponse buildOrderTrace(UUID orderId, UUID rootTransactionId, String rootTransactionCode) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng với mã: " + orderId));

        DepositRequest depositRequest = depositRequestRepository.findByOrderId(orderId).orElse(null);
        List<FundSourceTransaction> orderFundTxs = transactionRepository.findByOrderIdOrderByOccurredAtAsc(orderId);
        List<WalletTransaction> walletTxs = loadOrderWalletTransactions(orderId, depositRequest, orderFundTxs);
        List<SystemWalletTransaction> sysTxs = systemWalletTransactionRepository.findByOrderIdOrderByCreatedAtAsc(orderId);
        List<Shipment> shipments = shipmentRepository.findByOrderIdOrderByCreatedAtAsc(orderId);
        OrderCommissionSnapshot commissionSnapshot = orderCommissionSnapshotRepository.findByOrderId(orderId).orElse(null);
        OrderSettlement settlement = orderSettlementRepository.findByOrderId(orderId).orElse(null);

        List<UUID> shipmentIds = shipments.stream().map(Shipment::getId).toList();
        List<LalamovePaymentAllocation> allocations = shipmentIds.isEmpty()
                ? List.of()
                : lalamovePaymentAllocationRepository.findByShipmentIdInOrderByCreatedAtAsc(shipmentIds);
        Map<UUID, LalamovePayment> lalamovePaymentsById = loadLalamovePaymentsByAllocation(allocations);
        Map<UUID, String> userNames = resolveUserNames(
                collectOrderTraceActorIds(order, orderFundTxs, walletTxs, lalamovePaymentsById));

        List<FinancialTraceEventResponse> events = new ArrayList<>();
        Set<UUID> seenFundTxIds = new HashSet<>();
        OrderTraceTotals totals = new OrderTraceTotals();

        appendOrderBankPaymentEvents(events, order, depositRequest, userNames);
        appendOrderFundSourceEvents(events, orderFundTxs, userNames, seenFundTxIds, totals);
        appendOrderWalletEvents(events, walletTxs, userNames);
        appendOrderSystemLedgerEvents(events, order, sysTxs);
        appendOrderLalamoveEvents(events, shipments, allocations, lalamovePaymentsById, userNames, seenFundTxIds, totals);
        appendOrderRevenueEvents(events, order, commissionSnapshot, settlement, userNames, totals);

        List<FinancialTraceEventResponse> sorted = sequenceTraceEvents(events);
        return new TransactionFlowTraceResponse(
                "ORDER",
                rootTransactionId,
                rootTransactionCode,
                order.getId(),
                null,
                depositRequest != null ? depositRequest.getId() : null,
                shipments.size() == 1 ? shipments.get(0).getId() : null,
                null,
                totals.inflow,
                totals.outflow,
                totals.platformRevenue,
                null,
                sorted
        );
    }

    private List<WalletTransaction> loadOrderWalletTransactions(UUID orderId,
                                                                DepositRequest depositRequest,
                                                                List<FundSourceTransaction> orderFundTxs) {
        List<WalletTransaction> walletTxs = new ArrayList<>(walletTransactionRepository
                .findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(WalletTransactionReferenceType.ORDER, orderId));
        Set<UUID> seenWalletTxIds = new HashSet<>();
        for (WalletTransaction wtx : walletTxs) {
            if (wtx.getId() != null) {
                seenWalletTxIds.add(wtx.getId());
            }
        }
        Set<UUID> depositRequestIds = new HashSet<>();
        if (depositRequest != null && depositRequest.getId() != null) {
            depositRequestIds.add(depositRequest.getId());
        }
        for (FundSourceTransaction ftx : orderFundTxs) {
            if (ftx.getDepositRequestId() != null) {
                depositRequestIds.add(ftx.getDepositRequestId());
            }
        }
        for (UUID depReqId : depositRequestIds) {
            List<WalletTransaction> depWalletTxs = walletTransactionRepository
                    .findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(
                            WalletTransactionReferenceType.DEPOSIT_REQUEST, depReqId);
            for (WalletTransaction wtx : depWalletTxs) {
                if (wtx.getId() == null || seenWalletTxIds.add(wtx.getId())) {
                    walletTxs.add(wtx);
                }
            }
        }
        return walletTxs;
    }

    private Map<UUID, LalamovePayment> loadLalamovePaymentsByAllocation(List<LalamovePaymentAllocation> allocations) {
        Set<UUID> lalamovePaymentIds = new HashSet<>();
        for (LalamovePaymentAllocation alloc : allocations) {
            lalamovePaymentIds.add(alloc.getLalamovePaymentId());
        }
        Map<UUID, LalamovePayment> lalamovePaymentsById = new HashMap<>();
        if (!lalamovePaymentIds.isEmpty()) {
            for (LalamovePayment lp : lalamovePaymentRepository.findAllById(lalamovePaymentIds)) {
                lalamovePaymentsById.put(lp.getId(), lp);
            }
        }
        return lalamovePaymentsById;
    }

    private Set<UUID> collectOrderTraceActorIds(Order order,
                                                List<FundSourceTransaction> orderFundTxs,
                                                List<WalletTransaction> walletTxs,
                                                Map<UUID, LalamovePayment> lalamovePaymentsById) {
        Set<UUID> actorIds = new HashSet<>();
        if (order.getBuyer() != null) actorIds.add(order.getBuyer().getId());
        if (order.getSeller() != null) actorIds.add(order.getSeller().getId());
        for (WalletTransaction wtx : walletTxs) {
            if (wtx.getWallet() != null && wtx.getWallet().getUser() != null && wtx.getWallet().getUser().getId() != null) {
                actorIds.add(wtx.getWallet().getUser().getId());
            }
        }
        for (LalamovePayment lp : lalamovePaymentsById.values()) {
            if (lp.getRecordedBy() != null) actorIds.add(lp.getRecordedBy());
        }
        for (FundSourceTransaction ftx : orderFundTxs) {
            if (ftx.getConfirmedByStaffId() != null) actorIds.add(ftx.getConfirmedByStaffId());
            if (ftx.getRelatedUserId() != null) actorIds.add(ftx.getRelatedUserId());
        }
        return actorIds;
    }

    private void appendOrderBankPaymentEvents(List<FinancialTraceEventResponse> events,
                                              Order order,
                                              DepositRequest depositRequest,
                                              Map<UUID, String> userNames) {
        UUID buyerId = order.getBuyer() != null ? order.getBuyer().getId() : null;
        events.add(new FinancialTraceEventResponse(
                0,
                order.getCreatedAt(),
                FinancialTraceLayer.BUSINESS_EVENT,
                "ORDER_CREATED",
                "Khởi tạo đơn hàng",
                "Đơn hàng phương thức " + order.getPaymentMethod() + ", giá sản phẩm " + FinanceFormatUtils.scaleMoney(order.getFinalPrice())
                        + " + phí ship " + FinanceFormatUtils.scaleMoney(order.getShippingFee()),
                FinanceFormatUtils.scaleMoney(order.getFinalPrice().add(order.getShippingFee())),
                "VND",
                null,
                null,
                null,
                "ORDER",
                order.getId(),
                order.getId().toString().substring(0, 8).toUpperCase(Locale.ROOT),
                null,
                buyerId,
                buyerId == null ? null : userNames.get(buyerId),
                "BUYER",
                order.getStatus().name(),
                null
        ));

        if (depositRequest != null) {
            events.add(new FinancialTraceEventResponse(
                    0,
                    depositRequest.getCreatedAt(),
                    FinancialTraceLayer.BUSINESS_EVENT,
                    "ORDER_BANK_PAYMENT_REQUEST",
                    "Tạo yêu cầu chuyển khoản đơn hàng (" + depositRequest.getCode() + ")",
                    "Số tiền yêu cầu: " + FinanceFormatUtils.scaleMoney(depositRequest.getAmount())
                            + ", đã nhận: " + FinanceFormatUtils.scaleMoney(depositRequest.getReceivedAmount()),
                    FinanceFormatUtils.scaleMoney(depositRequest.getAmount()),
                    "VND",
                    "INFLOW",
                    null,
                    null,
                    "DEPOSIT_REQUEST",
                    depositRequest.getId(),
                    depositRequest.getCode(),
                    depositRequest.getSepayTransactionId() != null ? "SEPAY-" + depositRequest.getSepayTransactionId() : null,
                    buyerId,
                    buyerId == null ? null : userNames.get(buyerId),
                    "BUYER",
                    depositRequest.getStatus().name(),
                    null
            ));
        }
    }

    private void appendOrderFundSourceEvents(List<FinancialTraceEventResponse> events,
                                             List<FundSourceTransaction> orderFundTxs,
                                             Map<UUID, String> userNames,
                                             Set<UUID> seenFundTxIds,
                                             OrderTraceTotals totals) {
        for (FundSourceTransaction ftx : orderFundTxs) {
            if (ftx.getTransactionStatus() == FundTransactionStatus.CANCELLED
                    || ftx.getReconciliationStatus() == FundReconciliationStatus.REVERSED) {
                continue;
            }
            seenFundTxIds.add(ftx.getId());
            if (ftx.getDirection() == FundFlowDirection.INFLOW) {
                totals.inflow = FinanceFormatUtils.scaleMoney(totals.inflow.add(FinanceFormatUtils.scaleMoney(ftx.getAmount())));
            } else {
                totals.outflow = FinanceFormatUtils.scaleMoney(totals.outflow.add(FinanceFormatUtils.scaleMoney(ftx.getAmount())));
            }
            events.add(toFundTxTraceEvent(ftx, userNames));
        }
    }

    private void appendOrderWalletEvents(List<FinancialTraceEventResponse> events,
                                         List<WalletTransaction> walletTxs,
                                         Map<UUID, String> userNames) {
        for (WalletTransaction wtx : walletTxs) {
            UUID walletOwnerId = wtx.getWallet() != null && wtx.getWallet().getUser() != null
                    ? wtx.getWallet().getUser().getId() : null;
            events.add(new FinancialTraceEventResponse(
                    0,
                    wtx.getCreatedAt(),
                    FinancialTraceLayer.INTERNAL_WALLET_MOVEMENT,
                    "WALLET_" + wtx.getType().name(),
                    "Biến động ví nội bộ: " + wtx.getType().name(),
                    "Số dư trước: " + FinanceFormatUtils.scaleMoney(wtx.getBalanceBefore()) + " -> sau: " + FinanceFormatUtils.scaleMoney(wtx.getBalanceAfter()),
                    FinanceFormatUtils.scaleMoney(wtx.getAmount()),
                    "VND",
                    wtx.getAmount() != null && wtx.getAmount().signum() < 0 ? "OUTFLOW" : "INFLOW",
                    null,
                    null,
                    "WALLET_TRANSACTION",
                    wtx.getId(),
                    wtx.getType().name(),
                    null,
                    walletOwnerId,
                    walletOwnerId == null ? null : userNames.get(walletOwnerId),
                    null,
                    "POSTED",
                    null
            ));
        }
    }

    private void appendOrderSystemLedgerEvents(List<FinancialTraceEventResponse> events,
                                               Order order,
                                               List<SystemWalletTransaction> sysTxs) {
        for (SystemWalletTransaction stx : sysTxs) {
            boolean hasRevenue = stx.getRevenueDelta() != null && stx.getRevenueDelta().signum() > 0;
            FinancialTraceLayer layer = hasRevenue
                    ? FinancialTraceLayer.REVENUE_RECOGNITION
                    : FinancialTraceLayer.INTERNAL_SYSTEM_LEDGER;
            BigDecimal displayAmount = hasRevenue
                    ? FinanceFormatUtils.scaleMoney(stx.getRevenueDelta())
                    : FinanceFormatUtils.scaleMoney(stx.getHeldDelta().abs().max(stx.getShippingDelta().abs()));
            events.add(new FinancialTraceEventResponse(
                    0,
                    stx.getCreatedAt(),
                    layer,
                    "SYSTEM_WALLET_" + stx.getType().name(),
                    "Sổ cái ví hệ thống: " + stx.getType().name(),
                    "Held: " + FinanceFormatUtils.scaleMoney(stx.getHeldDelta())
                            + " | Shipping: " + FinanceFormatUtils.scaleMoney(stx.getShippingDelta())
                            + " | Revenue: " + FinanceFormatUtils.scaleMoney(stx.getRevenueDelta()),
                    displayAmount,
                    "VND",
                    null,
                    "SYSTEM_WALLET",
                    null,
                    "SYSTEM_WALLET_TX",
                    order.getId(),
                    String.valueOf(stx.getId()),
                    null,
                    null,
                    "SYSTEM",
                    "SYSTEM",
                    "POSTED",
                    null
            ));
        }
    }

    private void appendOrderLalamoveEvents(List<FinancialTraceEventResponse> events,
                                           List<Shipment> shipments,
                                           List<LalamovePaymentAllocation> allocations,
                                           Map<UUID, LalamovePayment> lalamovePaymentsById,
                                           Map<UUID, String> userNames,
                                           Set<UUID> seenFundTxIds,
                                           OrderTraceTotals totals) {
        for (Shipment shipment : shipments) {
            BigDecimal effectiveFee = shipment.getActualFee() != null
                    ? FinanceFormatUtils.scaleMoney(shipment.getActualFee())
                    : FinanceFormatUtils.scaleMoney(shipment.getQuotedFee());
            String trackingCode = shipment.getOrderCode() != null ? shipment.getOrderCode() : shipment.getClientOrderCode();
            events.add(new FinancialTraceEventResponse(
                    0,
                    shipment.getCreatedAt(),
                    FinancialTraceLayer.BUSINESS_EVENT,
                    "SHIPMENT_" + shipment.getLeg(),
                    "Vận đơn " + shipment.getProvider() + " (" + shipment.getLeg() + ")",
                    "Mã vận đơn: " + trackingCode + " | Trạng thái: " + shipment.getStatus(),
                    effectiveFee,
                    "VND",
                    "OUTFLOW",
                    null,
                    shipment.getProvider(),
                    "SHIPMENT",
                    shipment.getId(),
                    trackingCode,
                    null,
                    shipment.getSellerId(),
                    userNames.get(shipment.getSellerId()),
                    "SELLER",
                    shipment.getStatus(),
                    shipment.getPodUrl()
            ));
            for (FundSourceTransaction shipTx : transactionRepository.findByShipmentIdOrderByOccurredAtAsc(shipment.getId())) {
                if (shipTx.getTransactionStatus() == FundTransactionStatus.CANCELLED
                        || shipTx.getReconciliationStatus() == FundReconciliationStatus.REVERSED
                        || seenFundTxIds.contains(shipTx.getId())) {
                    continue;
                }
                seenFundTxIds.add(shipTx.getId());
                if (shipTx.getDirection() == FundFlowDirection.OUTFLOW) {
                    totals.outflow = FinanceFormatUtils.scaleMoney(totals.outflow.add(FinanceFormatUtils.scaleMoney(shipTx.getAmount())));
                }
                events.add(toFundTxTraceEvent(shipTx, userNames));
            }
        }
        appendOrderLalamoveAllocationEvents(events, allocations, lalamovePaymentsById, userNames, seenFundTxIds, totals);
    }

    private void appendOrderLalamoveAllocationEvents(List<FinancialTraceEventResponse> events,
                                                     List<LalamovePaymentAllocation> allocations,
                                                     Map<UUID, LalamovePayment> lalamovePaymentsById,
                                                     Map<UUID, String> userNames,
                                                     Set<UUID> seenFundTxIds,
                                                     OrderTraceTotals totals) {
        for (LalamovePaymentAllocation alloc : allocations) {
            LalamovePayment lp = lalamovePaymentsById.get(alloc.getLalamovePaymentId());
            if (lp == null
                    || "CANCELLED".equalsIgnoreCase(lp.getStatus())
                    || "REVERSED".equalsIgnoreCase(lp.getStatus())
                    || lp.getReconciliationStatus() == FundReconciliationStatus.REVERSED) {
                continue;
            }
            if (lp.getFundSourceTransactionId() != null && seenFundTxIds.contains(lp.getFundSourceTransactionId())) {
                continue;
            }
            if (lp.getFundSourceTransactionId() != null) {
                seenFundTxIds.add(lp.getFundSourceTransactionId());
            }
            totals.outflow = FinanceFormatUtils.scaleMoney(totals.outflow.add(FinanceFormatUtils.scaleMoney(alloc.getAllocatedAmount())));
            events.add(new FinancialTraceEventResponse(
                    0,
                    lp.getPaymentDate(),
                    FinancialTraceLayer.ACTUAL_BANK_OUTFLOW,
                    "LALAMOVE_PAYMENT_ALLOCATION",
                    "Phân bổ chi trả Lalamove (" + lp.getPaymentCode() + ")",
                    "Mô hình: " + lp.getPaymentModel() + (alloc.getNote() != null ? " | " + alloc.getNote() : ""),
                    FinanceFormatUtils.scaleMoney(alloc.getAllocatedAmount()),
                    lp.getCurrency(),
                    "OUTFLOW",
                    formatSourceAccountLabel(
                            lp.getSourceAccountCodeSnapshot(), lp.getSourceBankNameSnapshot(), lp.getSourceAccountNumberMasked()),
                    "LALAMOVE" + (lp.getProviderAccountLabel() != null ? " (" + lp.getProviderAccountLabel() + ")" : ""),
                    "LALAMOVE_PAYMENT",
                    lp.getId(),
                    lp.getPaymentCode(),
                    lp.getExternalBankReference(),
                    lp.getRecordedBy(),
                    lp.getRecordedBy() == null ? null : userNames.get(lp.getRecordedBy()),
                    "ADMIN",
                    lp.getReconciliationStatus().name(),
                    lp.getEvidenceUrl()
            ));
        }
    }

    private void appendOrderRevenueEvents(List<FinancialTraceEventResponse> events,
                                          Order order,
                                          OrderCommissionSnapshot commissionSnapshot,
                                          OrderSettlement settlement,
                                          Map<UUID, String> userNames,
                                          OrderTraceTotals totals) {
        if (commissionSnapshot != null) {
            events.add(new FinancialTraceEventResponse(
                    0,
                    commissionSnapshot.getSnapshottedAt(),
                    FinancialTraceLayer.REVENUE_RECOGNITION,
                    "COMMISSION_SNAPSHOT",
                    "Chốt quy tắc hoa hồng: " + commissionSnapshot.getRuleName(),
                    "Tỷ lệ: " + commissionSnapshot.getRate() + " | Cơ sở tính: " + FinanceFormatUtils.scaleMoney(commissionSnapshot.getCommissionBase()),
                    FinanceFormatUtils.scaleMoney(commissionSnapshot.getCommissionBase()),
                    commissionSnapshot.getCurrency(),
                    null,
                    null,
                    "PLATFORM_REVENUE",
                    "COMMISSION_SNAPSHOT",
                    commissionSnapshot.getId(),
                    commissionSnapshot.getRuleName(),
                    null,
                    null,
                    "SYSTEM",
                    "SYSTEM",
                    "LOCKED",
                    null
            ));
        }

        if (settlement != null) {
            totals.platformRevenue = FinanceFormatUtils.scaleMoney(settlement.getPlatformCommission());
            events.add(new FinancialTraceEventResponse(
                    0,
                    settlement.getSettledAt(),
                    FinancialTraceLayer.REVENUE_RECOGNITION,
                    "ORDER_SETTLEMENT",
                    "Quyết toán đơn hàng & ghi nhận doanh thu hoa hồng",
                    "Hoa hồng nền tảng: " + FinanceFormatUtils.scaleMoney(settlement.getPlatformCommission())
                            + " | Chi trả người bán (vào ví): " + FinanceFormatUtils.scaleMoney(settlement.getSellerPayout()),
                    FinanceFormatUtils.scaleMoney(settlement.getPlatformCommission()),
                    settlement.getCurrency(),
                    "INFLOW",
                    "SYSTEM_WALLET_HELD",
                    "PLATFORM_REVENUE",
                    "ORDER_SETTLEMENT",
                    settlement.getId(),
                    order.getId().toString().substring(0, 8).toUpperCase(Locale.ROOT),
                    null,
                    settlement.getSellerId(),
                    userNames.get(settlement.getSellerId()),
                    "SELLER",
                    "SETTLED",
                    null
            ));
        }
    }

    private TransactionFlowTraceResponse buildWithdrawalTrace(FundSourceTransaction tx) {
        List<FinancialTraceEventResponse> events = new ArrayList<>();
        Set<UUID> actorIds = collectUserIds(List.of(tx));
        if (tx.getRelatedUserId() != null) actorIds.add(tx.getRelatedUserId());

        WalletWithdrawal withdrawal = tx.getWithdrawalId() == null
                ? null
                : walletWithdrawalRepository.findById(tx.getWithdrawalId()).orElse(null);
        List<WalletTransaction> walletTxs = tx.getWithdrawalId() == null
                ? List.of()
                : walletTransactionRepository.findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(
                        WalletTransactionReferenceType.WITHDRAWAL, tx.getWithdrawalId());
        List<FundSourceTransactionHistory> historyRows =
                historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId());
        for (FundSourceTransactionHistory row : historyRows) {
            if (row.getActorId() != null) actorIds.add(row.getActorId());
        }

        Map<UUID, String> userNames = resolveUserNames(actorIds);

        if (withdrawal != null) {
            events.add(new FinancialTraceEventResponse(
                    0,
                    withdrawal.getCreatedAt(),
                    FinancialTraceLayer.BUSINESS_EVENT,
                    "WITHDRAWAL_REQUESTED",
                    "Người dùng tạo lệnh rút tiền (" + withdrawal.getRequestCode() + ")",
                    "Tài khoản nhận: " + withdrawal.getBankName() + " - " + FinanceFormatUtils.maskAccountNumber(withdrawal.getAccountNumber())
                            + " (" + withdrawal.getAccountHolderName() + ")",
                    FinanceFormatUtils.scaleMoney(withdrawal.getAmount()),
                    "VND",
                    "OUTFLOW",
                    "USER_WALLET",
                    withdrawal.getBankName() + " " + FinanceFormatUtils.maskAccountNumber(withdrawal.getAccountNumber()),
                    "WITHDRAWAL",
                    withdrawal.getId(),
                    withdrawal.getRequestCode(),
                    null,
                    tx.getRelatedUserId(),
                    tx.getRelatedUserName(),
                    tx.getRelatedUserRole(),
                    withdrawal.getStatus(),
                    null
            ));
            if (withdrawal.getAcceptedAt() != null) {
                UUID acceptedBy = withdrawal.getAcceptedBy() != null ? withdrawal.getAcceptedBy().getId() : tx.getAcceptedByStaffId();
                events.add(new FinancialTraceEventResponse(
                        0,
                        withdrawal.getAcceptedAt(),
                        FinancialTraceLayer.BUSINESS_EVENT,
                        "WITHDRAWAL_ACCEPTED",
                        "Nhân viên tiếp nhận lệnh rút tiền",
                        "Staff đã nhận xử lý yêu cầu " + withdrawal.getRequestCode(),
                        FinanceFormatUtils.scaleMoney(withdrawal.getAmount()),
                        "VND",
                        null,
                        null,
                        null,
                        "WITHDRAWAL",
                        withdrawal.getId(),
                        withdrawal.getRequestCode(),
                        null,
                        acceptedBy,
                        acceptedBy == null ? null : userNames.get(acceptedBy),
                        "STAFF",
                        "PROCESSING",
                        null
                ));
            }
        }

        for (WalletTransaction wtx : walletTxs) {
            events.add(new FinancialTraceEventResponse(
                    0,
                    wtx.getCreatedAt(),
                    FinancialTraceLayer.INTERNAL_WALLET_MOVEMENT,
                    "WALLET_" + wtx.getType().name(),
                    "Khấu trừ / hoàn trả ví nội bộ (" + wtx.getType().name() + ")",
                    "Số dư trước: " + FinanceFormatUtils.scaleMoney(wtx.getBalanceBefore()) + " -> sau: " + FinanceFormatUtils.scaleMoney(wtx.getBalanceAfter()),
                    FinanceFormatUtils.scaleMoney(wtx.getAmount()),
                    "VND",
                    wtx.getType() == WalletTransactionType.REFUND ? "INFLOW" : "OUTFLOW",
                    "USER_WALLET",
                    null,
                    "WALLET_TRANSACTION",
                    wtx.getId(),
                    wtx.getType().name(),
                    null,
                    tx.getRelatedUserId(),
                    tx.getRelatedUserName(),
                    tx.getRelatedUserRole(),
                    "POSTED",
                    null
            ));
        }

        events.add(toFundTxTraceEvent(tx, userNames));
        appendHistoryTraceEvents(events, historyRows, tx, userNames);

        List<FinancialTraceEventResponse> sorted = sequenceTraceEvents(events);
        return new TransactionFlowTraceResponse(
                "WITHDRAWAL",
                tx.getId(),
                tx.getTransactionCode(),
                null,
                tx.getWithdrawalId(),
                null,
                null,
                null,
                ZERO,
                FinanceFormatUtils.scaleMoney(tx.getAmount()),
                ZERO,
                "Số dư ví người dùng là số dư gộp (pooled wallet balance) từ nhiều nguồn (nạp ví, doanh thu bán hàng, hoàn tiền). Hệ thống không gán giả định một lệnh rút tiền thuộc về đơn hàng cụ thể nào.",
                sorted
        );
    }

    private TransactionFlowTraceResponse buildDepositTrace(FundSourceTransaction tx) {
        List<FinancialTraceEventResponse> events = new ArrayList<>();
        Set<UUID> actorIds = collectUserIds(List.of(tx));
        if (tx.getRelatedUserId() != null) actorIds.add(tx.getRelatedUserId());

        DepositRequest depositRequest = depositRequestRepository.findById(tx.getDepositRequestId()).orElse(null);
        List<WalletTransaction> walletTxs = walletTransactionRepository
                .findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(WalletTransactionReferenceType.DEPOSIT_REQUEST, tx.getDepositRequestId());
        List<FundSourceTransactionHistory> historyRows =
                historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId());
        for (FundSourceTransactionHistory row : historyRows) {
            if (row.getActorId() != null) actorIds.add(row.getActorId());
        }
        Map<UUID, String> userNames = resolveUserNames(actorIds);

        if (depositRequest != null) {
            events.add(new FinancialTraceEventResponse(
                    0,
                    depositRequest.getCreatedAt(),
                    FinancialTraceLayer.BUSINESS_EVENT,
                    "DEPOSIT_REQUEST_CREATED",
                    "Tạo yêu cầu nạp tiền vào ví (" + depositRequest.getCode() + ")",
                    "Số tiền yêu cầu: " + FinanceFormatUtils.scaleMoney(depositRequest.getAmount()),
                    FinanceFormatUtils.scaleMoney(depositRequest.getAmount()),
                    "VND",
                    "INFLOW",
                    null,
                    null,
                    "DEPOSIT_REQUEST",
                    depositRequest.getId(),
                    depositRequest.getCode(),
                    null,
                    tx.getRelatedUserId(),
                    tx.getRelatedUserName(),
                    tx.getRelatedUserRole(),
                    depositRequest.getStatus().name(),
                    null
            ));
        }

        events.add(toFundTxTraceEvent(tx, userNames));

        for (WalletTransaction wtx : walletTxs) {
            events.add(new FinancialTraceEventResponse(
                    0,
                    wtx.getCreatedAt(),
                    FinancialTraceLayer.INTERNAL_WALLET_MOVEMENT,
                    "WALLET_" + wtx.getType().name(),
                    "Cộng tiền vào ví nội bộ người dùng",
                    "Số dư trước: " + FinanceFormatUtils.scaleMoney(wtx.getBalanceBefore()) + " -> sau: " + FinanceFormatUtils.scaleMoney(wtx.getBalanceAfter()),
                    FinanceFormatUtils.scaleMoney(wtx.getAmount()),
                    "VND",
                    "INFLOW",
                    null,
                    "USER_WALLET",
                    "WALLET_TRANSACTION",
                    wtx.getId(),
                    wtx.getType().name(),
                    null,
                    tx.getRelatedUserId(),
                    tx.getRelatedUserName(),
                    tx.getRelatedUserRole(),
                    "POSTED",
                    null
            ));
        }

        appendHistoryTraceEvents(events, historyRows, tx, userNames);
        List<FinancialTraceEventResponse> sorted = sequenceTraceEvents(events);
        return new TransactionFlowTraceResponse(
                "DEPOSIT",
                tx.getId(),
                tx.getTransactionCode(),
                null,
                null,
                tx.getDepositRequestId(),
                null,
                null,
                FinanceFormatUtils.scaleMoney(tx.getAmount()),
                ZERO,
                ZERO,
                null,
                sorted
        );
    }

    private TransactionFlowTraceResponse buildLalamoveTrace(FundSourceTransaction tx) {
        List<FinancialTraceEventResponse> events = new ArrayList<>();
        Set<UUID> actorIds = collectUserIds(List.of(tx));
        List<FundSourceTransactionHistory> historyRows =
                historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId());
        for (FundSourceTransactionHistory row : historyRows) {
            if (row.getActorId() != null) actorIds.add(row.getActorId());
        }
        Map<UUID, String> userNames = resolveUserNames(actorIds);

        events.add(toFundTxTraceEvent(tx, userNames));

        if (tx.getLalamovePaymentId() != null) {
            List<LalamovePaymentAllocation> allocations = lalamovePaymentAllocationRepository
                    .findByLalamovePaymentIdOrderByCreatedAtAsc(tx.getLalamovePaymentId());
            for (LalamovePaymentAllocation alloc : allocations) {
                events.add(new FinancialTraceEventResponse(
                        0,
                        alloc.getCreatedAt(),
                        FinancialTraceLayer.BUSINESS_EVENT,
                        "LALAMOVE_ALLOCATION",
                        "Phân bổ vào vận đơn Lalamove",
                        alloc.getNote() != null ? alloc.getNote() : "Phân bổ chi phí cho shipment " + alloc.getShipmentId(),
                        FinanceFormatUtils.scaleMoney(alloc.getAllocatedAmount()),
                        "VND",
                        "OUTFLOW",
                        null,
                        "SHIPMENT",
                        "SHIPMENT",
                        alloc.getShipmentId(),
                        alloc.getOrderId() != null ? alloc.getOrderId().toString().substring(0, 8).toUpperCase(Locale.ROOT) : null,
                        null,
                        alloc.getCreatedBy(),
                        alloc.getCreatedBy() == null ? null : userNames.get(alloc.getCreatedBy()),
                        "ADMIN",
                        "ALLOCATED",
                        null
                ));
            }
        }

        appendHistoryTraceEvents(events, historyRows, tx, userNames);
        List<FinancialTraceEventResponse> sorted = sequenceTraceEvents(events);
        return new TransactionFlowTraceResponse(
                "LALAMOVE",
                tx.getId(),
                tx.getTransactionCode(),
                tx.getOrderId(),
                null,
                null,
                tx.getShipmentId(),
                tx.getLalamovePaymentId(),
                ZERO,
                FinanceFormatUtils.scaleMoney(tx.getAmount()),
                ZERO,
                null,
                sorted
        );
    }

    private TransactionFlowTraceResponse buildSingleTransactionTrace(FundSourceTransaction tx) {
        List<FinancialTraceEventResponse> events = new ArrayList<>();
        Set<UUID> actorIds = collectUserIds(List.of(tx));
        List<FundSourceTransactionHistory> historyRows =
                historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId());
        for (FundSourceTransactionHistory row : historyRows) {
            if (row.getActorId() != null) actorIds.add(row.getActorId());
        }
        Map<UUID, String> userNames = resolveUserNames(actorIds);

        events.add(toFundTxTraceEvent(tx, userNames));
        appendHistoryTraceEvents(events, historyRows, tx, userNames);
        List<FinancialTraceEventResponse> sorted = sequenceTraceEvents(events);
        BigDecimal inflow = tx.getDirection() == FundFlowDirection.INFLOW ? FinanceFormatUtils.scaleMoney(tx.getAmount()) : ZERO;
        BigDecimal outflow = tx.getDirection() == FundFlowDirection.OUTFLOW ? FinanceFormatUtils.scaleMoney(tx.getAmount()) : ZERO;
        return new TransactionFlowTraceResponse(
                "TRANSACTION",
                tx.getId(),
                tx.getTransactionCode(),
                tx.getOrderId(),
                tx.getWithdrawalId(),
                tx.getDepositRequestId(),
                tx.getShipmentId(),
                tx.getLalamovePaymentId(),
                inflow,
                outflow,
                ZERO,
                null,
                sorted
        );
    }

    private FinancialTraceEventResponse toFundTxTraceEvent(FundSourceTransaction tx, Map<UUID, String> userNames) {
        FinancialTraceLayer layer = tx.getDirection() == FundFlowDirection.INFLOW
                ? FinancialTraceLayer.ACTUAL_BANK_INFLOW
                : FinancialTraceLayer.ACTUAL_BANK_OUTFLOW;
        Instant ts = tx.getOccurredAt() != null
                ? tx.getOccurredAt()
                : (tx.getTransferredAt() != null ? tx.getTransferredAt() : tx.getCreatedAt());
        String sourceLabel = formatSourceAccountLabel(
                tx.getSourceAccountCodeSnapshot(), tx.getSourceBankNameSnapshot(), tx.getSourceAccountNumberMasked());
        String destLabel = tx.getDestinationBankName() != null
                ? tx.getDestinationBankName()
                        + (tx.getDestinationAccountNumber() != null ? " " + FinanceFormatUtils.maskAccountNumber(tx.getDestinationAccountNumber()) : "")
                : null;
        UUID actorId = tx.getConfirmedByStaffId() != null ? tx.getConfirmedByStaffId() : tx.getRelatedUserId();
        String actorName = actorId == null ? null : userNames.getOrDefault(actorId, tx.getRelatedUserName());
        String actorRole = tx.getConfirmedByStaffId() != null ? "STAFF" : tx.getRelatedUserRole();
        return new FinancialTraceEventResponse(
                0,
                ts,
                layer,
                tx.getTransactionType().name(),
                tx.getDirection() == FundFlowDirection.INFLOW
                        ? "Dòng tiền ngân hàng VÀO (" + tx.getTransactionType().name() + ")"
                        : "Dòng tiền ngân hàng RA (" + tx.getTransactionType().name() + ")",
                tx.getTransferDescription(),
                FinanceFormatUtils.scaleMoney(tx.getAmount()),
                tx.getCurrency(),
                tx.getDirection().name(),
                sourceLabel,
                destLabel,
                "FUND_SOURCE_TRANSACTION",
                tx.getId(),
                tx.getTransactionCode(),
                tx.getExternalBankReference(),
                actorId,
                actorName,
                actorRole,
                tx.getReconciliationStatus().name(),
                tx.getEvidenceUrl()
        );
    }

    private void appendHistoryTraceEvents(List<FinancialTraceEventResponse> events,
                                          List<FundSourceTransactionHistory> historyRows,
                                          FundSourceTransaction tx,
                                          Map<UUID, String> userNames) {
        for (FundSourceTransactionHistory row : historyRows) {
            events.add(new FinancialTraceEventResponse(
                    0,
                    row.getCreatedAt(),
                    FinancialTraceLayer.BUSINESS_EVENT,
                    "AUDIT_" + row.getAction(),
                    "Nhật ký đối soát: " + row.getAction(),
                    row.getReason(),
                    null,
                    tx.getCurrency(),
                    null,
                    null,
                    null,
                    "FUND_TRANSACTION_HISTORY",
                    row.getId(),
                    tx.getTransactionCode(),
                    tx.getExternalBankReference(),
                    row.getActorId(),
                    row.getActorId() == null ? null : userNames.get(row.getActorId()),
                    row.getActorRole(),
                    row.getNewReconciliationStatus() != null ? row.getNewReconciliationStatus().name() : null,
                    null
            ));
        }
    }

    private List<FinancialTraceEventResponse> sequenceTraceEvents(List<FinancialTraceEventResponse> rawEvents) {
        List<FinancialTraceEventResponse> sorted = new ArrayList<>(rawEvents);
        sorted.sort(Comparator.comparing(
                FinancialTraceEventResponse::timestamp,
                Comparator.nullsLast(Comparator.naturalOrder())
        ));
        List<FinancialTraceEventResponse> sequenced = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            FinancialTraceEventResponse e = sorted.get(i);
            sequenced.add(new FinancialTraceEventResponse(
                    i + 1,
                    e.timestamp(),
                    e.layer(),
                    e.eventType(),
                    e.title(),
                    e.description(),
                    e.amount(),
                    e.currency(),
                    e.direction(),
                    e.sourceAccountLabel(),
                    e.destinationAccountLabel(),
                    e.referenceType(),
                    e.referenceId(),
                    e.referenceCode(),
                    e.externalBankReference(),
                    e.actorId(),
                    e.actorName(),
                    e.actorRole(),
                    e.status(),
                    e.evidenceUrl()
            ));
        }
        return sequenced;
    }

    private static String formatSourceAccountLabel(String code, String bankName, String maskedNumber) {
        if (code == null && bankName == null && maskedNumber == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        if (code != null) sb.append(code);
        if (bankName != null) {
            if (!sb.isEmpty()) sb.append(" - ");
            sb.append(bankName);
        }
        if (maskedNumber != null) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(maskedNumber);
        }
        return sb.toString();
    }

    private void validateStaffWithdrawalEligibility(FundSourcePurpose purpose, boolean allowStaffWithdrawal) {
        if (allowStaffWithdrawal
                && purpose != FundSourcePurpose.OUTFLOW_ONLY
                && purpose != FundSourcePurpose.BOTH) {
            throw new BadRequestException(
                    "Chỉ tài khoản nguồn có mục đích OUTFLOW_ONLY hoặc BOTH mới được bật quyền Staff rút tiền");
        }
    }

    private void validateReconciliationTransition(FundSourceTransaction tx,
                                                  FundReconciliationStatus oldStatus,
                                                  FundReconciliationStatus newStatus,
                                                  String reason) {
        if (newStatus == null) {
            throw new BadRequestException("Trạng thái đối soát không được để trống");
        }
        if (newStatus == FundReconciliationStatus.NOT_RECORDED
                || newStatus == FundReconciliationStatus.PENDING_RECONCILIATION) {
            throw new BadRequestException("Không thể chuyển trạng thái đối soát thủ công sang " + newStatus);
        }
        if (oldStatus == newStatus) {
            throw new ConflictException("Giao dịch đã ở trạng thái đối soát " + newStatus);
        }

        if (newStatus == FundReconciliationStatus.RECONCILED) {
            if (tx.getSourceAccountId() == null) {
                throw new BadRequestException(
                        "Không thể đánh dấu đã đối soát (RECONCILED) khi giao dịch chưa có tài khoản nguồn (NOT_RECORDED)");
            }
            if (oldStatus != FundReconciliationStatus.PENDING_RECONCILIATION
                    && oldStatus != FundReconciliationStatus.UNDER_REVIEW
                    && oldStatus != FundReconciliationStatus.MISMATCH) {
                throw new ConflictException("Không thể chuyển trạng thái đối soát từ " + oldStatus + " sang RECONCILED");
            }
            return;
        }

        if (reason == null || reason.length() < 5) {
            throw new BadRequestException("Vui lòng nhập lý do đối soát tối thiểu 5 ký tự cho trạng thái " + newStatus);
        }

        boolean allowed = switch (newStatus) {
            case UNDER_REVIEW -> oldStatus == FundReconciliationStatus.NOT_RECORDED
                    || oldStatus == FundReconciliationStatus.PENDING_RECONCILIATION
                    || oldStatus == FundReconciliationStatus.MISMATCH;
            case MISMATCH -> oldStatus == FundReconciliationStatus.NOT_RECORDED
                    || oldStatus == FundReconciliationStatus.PENDING_RECONCILIATION
                    || oldStatus == FundReconciliationStatus.UNDER_REVIEW
                    || oldStatus == FundReconciliationStatus.RECONCILED;
            case REVERSED -> oldStatus == FundReconciliationStatus.PENDING_RECONCILIATION
                    || oldStatus == FundReconciliationStatus.UNDER_REVIEW
                    || oldStatus == FundReconciliationStatus.MISMATCH;
            default -> false;
        };

        if (!allowed) {
            throw new ConflictException("Không thể chuyển trạng thái đối soát từ " + oldStatus + " sang " + newStatus);
        }
    }

    private Specification<FundSourceTransaction> buildTransactionFilterSpec(String q,
                                                                            FundFlowDirection direction,
                                                                            FundSourceTransactionType transactionType,
                                                                            UUID sourceAccountId,
                                                                            UUID staffId,
                                                                            String relatedRole,
                                                                            FundReconciliationStatus reconciliationStatus,
                                                                            UUID orderId,
                                                                            UUID shipmentId,
                                                                            UUID withdrawalId,
                                                                            String bankName,
                                                                            Instant from,
                                                                            Instant to,
                                                                            boolean applyDefaultOccurredSort) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.notEqual(root.get("transactionStatus"), FundTransactionStatus.CANCELLED));

            String keyword = FinanceFormatUtils.trimToNull(q);
            if (keyword != null) {
                String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("transactionCode"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("referenceCode"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("externalBankReference"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("relatedUserName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("sourceAccountCodeSnapshot"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("sourceBankNameSnapshot"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("destinationAccountHolder"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("destinationAccountNumber"), "")), pattern)
                ));
            }
            if (direction != null) {
                predicates.add(cb.equal(root.get("direction"), direction));
            }
            if (transactionType != null) {
                predicates.add(cb.equal(root.get("transactionType"), transactionType));
            }
            if (sourceAccountId != null) {
                predicates.add(cb.equal(root.get("sourceAccountId"), sourceAccountId));
            }
            if (staffId != null) {
                predicates.add(cb.or(
                        cb.equal(root.get("acceptedByStaffId"), staffId),
                        cb.equal(root.get("evidenceUploadedByStaffId"), staffId),
                        cb.equal(root.get("confirmedByStaffId"), staffId)
                ));
            }
            String roleFilter = FinanceFormatUtils.trimToNull(relatedRole);
            if (roleFilter != null) {
                predicates.add(cb.equal(cb.upper(root.get("relatedUserRole")), roleFilter.toUpperCase(Locale.ROOT)));
            }
            if (reconciliationStatus != null) {
                predicates.add(cb.equal(root.get("reconciliationStatus"), reconciliationStatus));
            }
            if (orderId != null) {
                predicates.add(cb.equal(root.get("orderId"), orderId));
            }
            if (shipmentId != null) {
                predicates.add(cb.equal(root.get("shipmentId"), shipmentId));
            }
            if (withdrawalId != null) {
                predicates.add(cb.equal(root.get("withdrawalId"), withdrawalId));
            }
            String bankFilter = FinanceFormatUtils.trimToNull(bankName);
            if (bankFilter != null) {
                String bankPattern = "%" + bankFilter.toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("sourceBankNameSnapshot"), "")), bankPattern),
                        cb.like(cb.lower(cb.coalesce(root.get("destinationBankName"), "")), bankPattern)
                ));
            }

            Expression<Instant> effectiveTime = cb.coalesce(
                    cb.coalesce(root.get("occurredAt"), root.get("transferredAt")),
                    root.get("createdAt")
            );
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(effectiveTime, from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(effectiveTime, to));
            }
            if (applyDefaultOccurredSort && query != null
                    && query.getResultType() != Long.class
                    && query.getResultType() != long.class) {
                query.orderBy(
                        cb.desc(effectiveTime),
                        cb.desc(root.get("createdAt")),
                        cb.desc(root.get("id"))
                );
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private FundSourceTransactionResponse toDetailedTransactionResponse(FundSourceTransaction tx) {
        List<FundSourceTransactionHistory> historyRows =
                historyRepository.findByFundTransactionIdOrderByCreatedAtAsc(tx.getId());
        Set<UUID> userIds = collectUserIds(List.of(tx));
        for (FundSourceTransactionHistory row : historyRows) {
            if (row.getActorId() != null) {
                userIds.add(row.getActorId());
            }
        }
        Map<UUID, String> userNames = resolveUserNames(userIds);
        List<FundSourceTransactionHistoryResponse> historyResponses = historyRows.stream()
                .map(row -> fundSourceMapper.toTransactionHistoryResponse(row, userNames))
                .toList();
        return toTransactionResponse(tx, userNames, true, historyResponses);
    }

    private FundSourceTransactionResponse toTransactionResponse(FundSourceTransaction tx,
                                                                Map<UUID, String> userNames,
                                                                boolean includeFullDestinationAccount,
                                                                List<FundSourceTransactionHistoryResponse> history) {
        return fundSourceMapper.toTransactionResponse(tx, userNames, includeFullDestinationAccount, history);
    }

    private PlatformFundSourceAccountResponse toAccountResponse(PlatformFundSourceAccount account,
                                                                AccountMetrics metrics,
                                                                boolean includeFullAccountNumber) {
        AccountMetrics effective = metrics != null ? metrics : AccountMetrics.EMPTY;
        return fundSourceMapper.toAccountResponse(
                account,
                effective.totalInflow(),
                effective.totalOutflow(),
                effective.transactionCount(),
                effective.pendingReconciliationCount(),
                effective.mismatchCount(),
                includeFullAccountNumber
        );
    }

    private Map<UUID, AccountMetrics> loadAccountMetrics() {
        List<Object[]> rows = transactionRepository.aggregateBySourceAccount(
                FundTransactionStatus.CANCELLED, FundReconciliationStatus.REVERSED);
        Map<UUID, AccountMetrics> map = new HashMap<>();
        if (rows == null) {
            return map;
        }
        for (Object[] row : rows) {
            if (row == null || row.length < 6 || row[0] == null) {
                continue;
            }
            UUID accountId = (UUID) row[0];
            BigDecimal inflow = toBigDecimal(row[1]);
            BigDecimal outflow = toBigDecimal(row[2]);
            long txCount = toLong(row[3]);
            long pendingCount = toLong(row[4]);
            long mismatchCount = toLong(row[5]);
            map.put(accountId, new AccountMetrics(inflow, outflow, txCount, pendingCount, mismatchCount));
        }
        return map;
    }

    private void saveAccountAudit(UUID accountId,
                                  String action,
                                  FundSourceAccountStatus oldStatus,
                                  FundSourceAccountStatus newStatus,
                                  String changeSummary,
                                  String reason,
                                  UUID actorId) {
        PlatformFundSourceAccountAudit audit = new PlatformFundSourceAccountAudit();
        audit.setSourceAccountId(accountId);
        audit.setAction(action);
        audit.setOldStatus(oldStatus);
        audit.setNewStatus(newStatus);
        audit.setChangeSummary(changeSummary);
        audit.setReason(reason);
        audit.setActorId(actorId);
        auditRepository.save(audit);
    }

    private void saveTransactionHistory(UUID fundTransactionId,
                                        FundReconciliationStatus oldStatus,
                                        FundReconciliationStatus newStatus,
                                        String action,
                                        String reason,
                                        UUID actorId,
                                        String actorRole) {
        FundSourceTransactionHistory history = new FundSourceTransactionHistory();
        history.setFundTransactionId(fundTransactionId);
        history.setOldReconciliationStatus(oldStatus);
        history.setNewReconciliationStatus(newStatus);
        history.setAction(action);
        history.setReason(reason);
        history.setActorId(actorId);
        history.setActorRole(actorRole);
        historyRepository.save(history);
    }

    private Set<UUID> collectUserIds(Collection<FundSourceTransaction> transactions) {
        Set<UUID> ids = new HashSet<>();
        for (FundSourceTransaction tx : transactions) {
            if (tx.getAcceptedByStaffId() != null) ids.add(tx.getAcceptedByStaffId());
            if (tx.getEvidenceUploadedByStaffId() != null) ids.add(tx.getEvidenceUploadedByStaffId());
            if (tx.getConfirmedByStaffId() != null) ids.add(tx.getConfirmedByStaffId());
            if (tx.getReconciledBy() != null) ids.add(tx.getReconciledBy());
        }
        return ids;
    }

    private Map<UUID, String> resolveUserNames(Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> names = new HashMap<>();
        for (User user : userRepository.findAllById(userIds)) {
            if (user != null && user.getId() != null) {
                names.put(user.getId(), resolveDisplayName(user));
            }
        }
        return names;
    }

    private String resolveDisplayName(User user) {
        if (user == null) {
            return null;
        }
        if (user.getProfile() != null && user.getProfile().getFullName() != null
                && !user.getProfile().getFullName().isBlank()) {
            return user.getProfile().getFullName().trim();
        }
        return user.getEmail();
    }

    private String resolvePrimaryRole(User user) {
        if (user == null) {
            return "UNKNOWN";
        }
        if (user.hasRole("INSPECTION_CENTER")) return "INSPECTION_CENTER";
        if (user.hasRole("INSPECTOR")) return "INSPECTOR";
        if (user.hasRole("SELLER")) return "SELLER";
        if (user.hasRole("BUYER")) return "BUYER";
        if (user.hasRole("STAFF")) return "STAFF";
        if (user.hasRole("ADMIN")) return "ADMIN";
        return "UNKNOWN";
    }

    private String generateTransactionCode(Instant now) {
        String datePart = CODE_DATE_FORMAT.format(now);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        return "SLFT-" + datePart + "-" + randomPart;
    }

    private static String normalizeCode(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null) return ZERO;
        if (value instanceof BigDecimal bd) return bd;
        if (value instanceof Number num) return BigDecimal.valueOf(num.doubleValue());
        return ZERO;
    }

    private static long toLong(Object value) {
        if (value == null) return 0L;
        if (value instanceof Number num) return num.longValue();
        return 0L;
    }

    private static final class OrderTraceTotals {
        private BigDecimal inflow = ZERO;
        private BigDecimal outflow = ZERO;
        private BigDecimal platformRevenue = ZERO;
    }

    private record AccountMetrics(
            BigDecimal totalInflow,
            BigDecimal totalOutflow,
            long transactionCount,
            long pendingReconciliationCount,
            long mismatchCount
    ) {
        private static final AccountMetrics EMPTY = new AccountMetrics(ZERO, ZERO, 0L, 0L, 0L);
    }
}
