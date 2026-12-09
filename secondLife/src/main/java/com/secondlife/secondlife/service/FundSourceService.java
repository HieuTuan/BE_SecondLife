package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.request.FundReconciliationUpdateRequest;
import com.secondlife.secondlife.dto.request.FundSourceAssignAccountRequest;
import com.secondlife.secondlife.dto.request.FundSourceStatusUpdateRequest;
import com.secondlife.secondlife.dto.request.PlatformFundSourceAccountRequest;
import com.secondlife.secondlife.dto.response.FundFlowSummaryResponse;
import com.secondlife.secondlife.dto.response.FundSourceTransactionResponse;
import com.secondlife.secondlife.dto.response.PlatformFundSourceAccountAuditResponse;
import com.secondlife.secondlife.dto.response.PlatformFundSourceAccountResponse;
import com.secondlife.secondlife.dto.response.StaffFundSourceOptionResponse;
import com.secondlife.secondlife.dto.response.TransactionFlowTraceResponse;
import com.secondlife.secondlife.entity.WalletWithdrawal;
import com.secondlife.secondlife.enums.FundFlowDirection;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.FundSourceTransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface FundSourceService {

    List<PlatformFundSourceAccountResponse> getAllFundSourceAccounts();

    PlatformFundSourceAccountResponse getFundSourceAccount(UUID id);

    PlatformFundSourceAccountResponse createFundSourceAccount(PlatformFundSourceAccountRequest request, UUID adminId);

    PlatformFundSourceAccountResponse updateFundSourceAccount(UUID id, PlatformFundSourceAccountRequest request, UUID adminId);

    PlatformFundSourceAccountResponse updateFundSourceStatus(UUID id, FundSourceStatusUpdateRequest request, UUID adminId);

    List<PlatformFundSourceAccountAuditResponse> getFundSourceAudits(UUID sourceAccountId);

    List<StaffFundSourceOptionResponse> getActiveStaffWithdrawalSources();

    FundSourceTransactionResponse recordWithdrawalTransfer(WalletWithdrawal withdrawal,
                                                           UUID sourceAccountId,
                                                           String bankTransactionRef,
                                                           UUID confirmedByStaffId);

    FundSourceTransactionResponse recordSePayInflow(Long sepayTransactionId,
                                                    String depositCode,
                                                    BigDecimal amount,
                                                    String receivingAccountNumber,
                                                    String bankReference,
                                                    Instant occurredAt,
                                                    UUID depositRequestId,
                                                    UUID orderId,
                                                    UUID relatedUserId,
                                                    String relatedUserName,
                                                    String relatedUserRole);

    FundSourceTransactionResponse recordLalamoveOutflow(UUID lalamovePaymentId,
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
                                                        UUID actorId);

    FundSourceTransactionResponse recordLalamoveOutflow(UUID lalamovePaymentId,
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
                                                        FundReconciliationStatus initialReconciliationStatus);

    void cancelLalamoveOutflow(UUID lalamovePaymentId, UUID actorId, String reason);

    void markWithdrawalRefundedToWallet(UUID withdrawalId, UUID actorId, String reason);

    void cancelWithdrawalTransferForRetry(UUID withdrawalId, UUID actorId, String reason);

    Map<UUID, FundSourceTransactionResponse> getFundTransactionSummariesByWithdrawalIds(Collection<UUID> withdrawalIds);

    FundFlowSummaryResponse getFundFlowSummary(Instant from, Instant to);

    Page<FundSourceTransactionResponse> getFundFlowTransactions(String q,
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
                                                                Pageable pageable);

    FundSourceTransactionResponse getFundFlowTransactionDetail(UUID id);

    FundSourceTransactionResponse getFundFlowTransactionByWithdrawalId(UUID withdrawalId);

    FundSourceTransactionResponse updateReconciliationStatus(UUID id, FundReconciliationUpdateRequest request, UUID adminId);

    FundSourceTransactionResponse assignSourceAccountToTransaction(UUID id, FundSourceAssignAccountRequest request, UUID adminId);

    void ensureDefaultSePaySourceAccountAndBackfill();

    TransactionFlowTraceResponse getTransactionTrace(UUID transactionId);

    TransactionFlowTraceResponse getOrderFinancialTrace(UUID orderId);
}
