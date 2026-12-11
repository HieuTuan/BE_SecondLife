package com.secondlife.secondlife.mapper;

import com.secondlife.secondlife.common.FinanceFormatUtils;
import com.secondlife.secondlife.config.MapStructConfiguration;
import com.secondlife.secondlife.dto.response.FundSourceTransactionHistoryResponse;
import com.secondlife.secondlife.dto.response.FundSourceTransactionResponse;
import com.secondlife.secondlife.dto.response.PlatformFundSourceAccountResponse;
import com.secondlife.secondlife.dto.response.StaffFundSourceOptionResponse;
import com.secondlife.secondlife.entity.FundSourceTransaction;
import com.secondlife.secondlife.entity.FundSourceTransactionHistory;
import com.secondlife.secondlife.entity.PlatformFundSourceAccount;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class FundSourceMapper {

    private final Delegate delegate;

    public FundSourceMapper(Delegate delegate) {
        this.delegate = delegate;
    }

    public PlatformFundSourceAccountResponse toAccountResponse(PlatformFundSourceAccount account,
                                                               BigDecimal totalInflow,
                                                               BigDecimal totalOutflow,
                                                               long transactionCount,
                                                               long pendingReconciliationCount,
                                                               long mismatchCount,
                                                               boolean includeFullAccountNumber) {
        BigDecimal scaledInflow = FinanceFormatUtils.scaleMoney(totalInflow);
        BigDecimal scaledOutflow = FinanceFormatUtils.scaleMoney(totalOutflow);
        BigDecimal netRecordedFlow = FinanceFormatUtils.scaleMoney(scaledInflow.subtract(scaledOutflow));
        String fullAccountNumber = includeFullAccountNumber ? account.getAccountNumber() : null;
        return delegate.toAccountResponse(
                account,
                fullAccountNumber,
                scaledInflow,
                scaledOutflow,
                netRecordedFlow,
                transactionCount,
                pendingReconciliationCount,
                mismatchCount
        );
    }

    public StaffFundSourceOptionResponse toStaffOptionResponse(PlatformFundSourceAccount account,
                                                               BigDecimal totalInflow,
                                                               BigDecimal totalOutflow) {
        BigDecimal scaledInflow = FinanceFormatUtils.scaleMoney(totalInflow);
        BigDecimal scaledOutflow = FinanceFormatUtils.scaleMoney(totalOutflow);
        BigDecimal netRecordedFlow = FinanceFormatUtils.scaleMoney(scaledInflow.subtract(scaledOutflow));
        return delegate.toStaffOptionResponse(account, scaledInflow, scaledOutflow, netRecordedFlow);
    }

    public FundSourceTransactionResponse toTransactionResponse(FundSourceTransaction tx,
                                                               Map<UUID, String> userNames,
                                                               boolean includeFullDestinationAccount,
                                                               List<FundSourceTransactionHistoryResponse> history) {
        Map<UUID, String> safeNames = userNames != null ? userNames : Map.of();
        String fullDestinationAccount = includeFullDestinationAccount ? tx.getDestinationAccountNumber() : null;
        String acceptedByStaffName = tx.getAcceptedByStaffId() == null ? null : safeNames.get(tx.getAcceptedByStaffId());
        String evidenceUploadedByStaffName = tx.getEvidenceUploadedByStaffId() == null
                ? null : safeNames.get(tx.getEvidenceUploadedByStaffId());
        String confirmedByStaffName = tx.getConfirmedByStaffId() == null
                ? null : safeNames.get(tx.getConfirmedByStaffId());
        String reconciledByName = tx.getReconciledBy() == null ? null : safeNames.get(tx.getReconciledBy());
        Instant effectiveOccurredAt = tx.getOccurredAt() != null
                ? tx.getOccurredAt()
                : (tx.getTransferredAt() != null ? tx.getTransferredAt() : tx.getCreatedAt());
        return delegate.toTransactionResponse(
                tx,
                fullDestinationAccount,
                acceptedByStaffName,
                evidenceUploadedByStaffName,
                confirmedByStaffName,
                reconciledByName,
                history,
                effectiveOccurredAt
        );
    }

    public FundSourceTransactionHistoryResponse toTransactionHistoryResponse(FundSourceTransactionHistory row,
                                                                             Map<UUID, String> userNames) {
        Map<UUID, String> safeNames = userNames != null ? userNames : Map.of();
        String actorName = row.getActorId() == null ? null : safeNames.get(row.getActorId());
        return delegate.toTransactionHistoryResponse(row, actorName);
    }

    @Mapper(config = MapStructConfiguration.class)
    public interface Delegate {

        @Mapping(target = "accountNumberMasked", source = "account.accountNumber", qualifiedByName = "maskAccountNumber")
        @Mapping(target = "accountNumber", source = "fullAccountNumber")
        @Mapping(target = "totalInflow", source = "totalInflow")
        @Mapping(target = "totalOutflow", source = "totalOutflow")
        @Mapping(target = "netRecordedFlow", source = "netRecordedFlow")
        @Mapping(target = "transactionCount", source = "transactionCount")
        @Mapping(target = "pendingReconciliationCount", source = "pendingReconciliationCount")
        @Mapping(target = "mismatchCount", source = "mismatchCount")
        PlatformFundSourceAccountResponse toAccountResponse(PlatformFundSourceAccount account,
                                                            String fullAccountNumber,
                                                            BigDecimal totalInflow,
                                                            BigDecimal totalOutflow,
                                                            BigDecimal netRecordedFlow,
                                                            long transactionCount,
                                                            long pendingReconciliationCount,
                                                            long mismatchCount);

        @Mapping(target = "accountNumberMasked", source = "account.accountNumber", qualifiedByName = "maskAccountNumber")
        @Mapping(target = "totalInflow", source = "totalInflow")
        @Mapping(target = "totalOutflow", source = "totalOutflow")
        @Mapping(target = "netRecordedFlow", source = "netRecordedFlow")
        StaffFundSourceOptionResponse toStaffOptionResponse(PlatformFundSourceAccount account,
                                                            BigDecimal totalInflow,
                                                            BigDecimal totalOutflow,
                                                            BigDecimal netRecordedFlow);

        @Mapping(target = "sourceAccountCode", source = "tx.sourceAccountCodeSnapshot")
        @Mapping(target = "sourceBankName", source = "tx.sourceBankNameSnapshot")
        @Mapping(target = "sourceAccountHolder", source = "tx.sourceAccountHolderSnapshot")
        @Mapping(target = "destinationAccountNumberMasked", source = "tx.destinationAccountNumber", qualifiedByName = "maskAccountNumber")
        @Mapping(target = "destinationAccountNumber", source = "fullDestinationAccount")
        @Mapping(target = "amount", source = "tx.amount", qualifiedByName = "scaleMoney")
        @Mapping(target = "acceptedByStaffName", source = "acceptedByStaffName")
        @Mapping(target = "evidenceUploadedByStaffName", source = "evidenceUploadedByStaffName")
        @Mapping(target = "confirmedByStaffName", source = "confirmedByStaffName")
        @Mapping(target = "reconciledByName", source = "reconciledByName")
        @Mapping(target = "history", source = "history")
        @Mapping(target = "occurredAt", source = "effectiveOccurredAt")
        FundSourceTransactionResponse toTransactionResponse(FundSourceTransaction tx,
                                                            String fullDestinationAccount,
                                                            String acceptedByStaffName,
                                                            String evidenceUploadedByStaffName,
                                                            String confirmedByStaffName,
                                                            String reconciledByName,
                                                            List<FundSourceTransactionHistoryResponse> history,
                                                            Instant effectiveOccurredAt);

        @Mapping(target = "actorName", source = "actorName")
        FundSourceTransactionHistoryResponse toTransactionHistoryResponse(FundSourceTransactionHistory row,
                                                                          String actorName);

        @Named("maskAccountNumber")
        default String maskAccountNumber(String raw) {
            return FinanceFormatUtils.maskAccountNumber(raw);
        }

        @Named("scaleMoney")
        default BigDecimal scaleMoney(BigDecimal value) {
            return FinanceFormatUtils.scaleMoney(value);
        }
    }
}
