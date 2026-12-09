package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.FundSourceTransaction;
import com.secondlife.secondlife.enums.FundFlowDirection;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.FundSourceTransactionType;
import com.secondlife.secondlife.enums.FundTransactionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FundSourceTransactionRepository extends JpaRepository<FundSourceTransaction, UUID>,
        JpaSpecificationExecutor<FundSourceTransaction> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM FundSourceTransaction t WHERE t.id = :id")
    Optional<FundSourceTransaction> findByIdForUpdate(@Param("id") UUID id);

    Optional<FundSourceTransaction> findByWithdrawalIdAndTransactionStatusNot(UUID withdrawalId,
                                                                              FundTransactionStatus excludedStatus);

    Optional<FundSourceTransaction> findByLalamovePaymentIdAndTransactionStatusNot(UUID lalamovePaymentId,
                                                                                   FundTransactionStatus excludedStatus);

    List<FundSourceTransaction> findByWithdrawalIdInAndTransactionStatusNot(Collection<UUID> withdrawalIds,
                                                                            FundTransactionStatus excludedStatus);

    Optional<FundSourceTransaction> findBySepayTransactionIdAndTransactionStatusNot(Long sepayTransactionId,
                                                                                    FundTransactionStatus excludedStatus);

    List<FundSourceTransaction> findByOrderIdOrderByOccurredAtAsc(UUID orderId);

    List<FundSourceTransaction> findByShipmentIdOrderByOccurredAtAsc(UUID shipmentId);

    List<FundSourceTransaction> findByDepositRequestIdOrderByOccurredAtAsc(UUID depositRequestId);

    List<FundSourceTransaction> findBySourceAccountIdIsNullAndDirectionAndTransactionTypeInAndTransactionStatusNot(
            FundFlowDirection direction,
            Collection<FundSourceTransactionType> transactionTypes,
            FundTransactionStatus excludedStatus);

    boolean existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNot(
            UUID sourceAccountId,
            String externalBankReference,
            FundTransactionStatus excludedStatus);

    boolean existsBySourceAccountIdAndExternalBankReferenceIgnoreCaseAndTransactionStatusNotAndIdNot(
            UUID sourceAccountId,
            String externalBankReference,
            FundTransactionStatus excludedStatus,
            UUID id);

    @Query("""
            SELECT COALESCE(SUM(t.amount), 0)
            FROM FundSourceTransaction t
            WHERE t.direction = :direction
              AND t.transactionType NOT IN (
                  com.secondlife.secondlife.enums.FundSourceTransactionType.PROFIT_SWEEP_IN,
                  com.secondlife.secondlife.enums.FundSourceTransactionType.PROFIT_SWEEP_OUT
              )
              AND t.transactionStatus <> :cancelled
              AND t.reconciliationStatus <> :reversed
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) >= :from
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) < :to
            """)
    BigDecimal sumAmountByDirectionInRange(@Param("direction") FundFlowDirection direction,
                                           @Param("cancelled") FundTransactionStatus cancelled,
                                           @Param("reversed") FundReconciliationStatus reversed,
                                           @Param("from") Instant from,
                                           @Param("to") Instant to);

    @Query("""
            SELECT COALESCE(SUM(t.amount), 0)
            FROM FundSourceTransaction t
            WHERE t.direction = :direction
              AND t.transactionType = :txType
              AND t.transactionStatus <> :cancelled
              AND t.reconciliationStatus <> :reversed
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) >= :from
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) < :to
            """)
    BigDecimal sumAmountByDirectionAndTypeInRange(@Param("direction") FundFlowDirection direction,
                                                  @Param("txType") FundSourceTransactionType txType,
                                                  @Param("cancelled") FundTransactionStatus cancelled,
                                                  @Param("reversed") FundReconciliationStatus reversed,
                                                  @Param("from") Instant from,
                                                  @Param("to") Instant to);

    @Query("""
            SELECT COALESCE(SUM(t.amount), 0)
            FROM FundSourceTransaction t
            WHERE t.direction = :direction
              AND t.transactionType IN :txTypes
              AND t.transactionStatus <> :cancelled
              AND t.reconciliationStatus <> :reversed
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) >= :from
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) < :to
            """)
    BigDecimal sumAmountByTypesInRange(@Param("direction") FundFlowDirection direction,
                                       @Param("txTypes") Collection<FundSourceTransactionType> txTypes,
                                       @Param("cancelled") FundTransactionStatus cancelled,
                                       @Param("reversed") FundReconciliationStatus reversed,
                                       @Param("from") Instant from,
                                       @Param("to") Instant to);

    @Query("""
            SELECT COUNT(t)
            FROM FundSourceTransaction t
            WHERE t.reconciliationStatus = :status
              AND t.transactionStatus <> :cancelled
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) >= :from
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) < :to
            """)
    long countByReconciliationStatusInRange(@Param("status") FundReconciliationStatus status,
                                            @Param("cancelled") FundTransactionStatus cancelled,
                                            @Param("from") Instant from,
                                            @Param("to") Instant to);

    @Query("""
            SELECT COUNT(t)
            FROM FundSourceTransaction t
            WHERE t.direction = :direction
              AND t.transactionStatus <> :cancelled
              AND t.reconciliationStatus <> :reversed
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) >= :from
              AND COALESCE(t.occurredAt, t.transferredAt, t.createdAt) < :to
            """)
    long countByDirectionInRange(@Param("direction") FundFlowDirection direction,
                                 @Param("cancelled") FundTransactionStatus cancelled,
                                 @Param("reversed") FundReconciliationStatus reversed,
                                 @Param("from") Instant from,
                                 @Param("to") Instant to);

    @Query("""
            SELECT t.sourceAccountId,
                   COALESCE(SUM(CASE WHEN t.direction = com.secondlife.secondlife.enums.FundFlowDirection.INFLOW THEN t.amount ELSE 0 END), 0),
                   COALESCE(SUM(CASE WHEN t.direction = com.secondlife.secondlife.enums.FundFlowDirection.OUTFLOW THEN t.amount ELSE 0 END), 0),
                   COUNT(t),
                   SUM(CASE WHEN t.reconciliationStatus = com.secondlife.secondlife.enums.FundReconciliationStatus.PENDING_RECONCILIATION THEN 1 ELSE 0 END),
                   SUM(CASE WHEN t.reconciliationStatus = com.secondlife.secondlife.enums.FundReconciliationStatus.MISMATCH THEN 1 ELSE 0 END)
            FROM FundSourceTransaction t
            WHERE t.sourceAccountId IS NOT NULL
              AND t.transactionStatus <> :cancelled
              AND t.reconciliationStatus <> :reversed
            GROUP BY t.sourceAccountId
            """)
    List<Object[]> aggregateBySourceAccount(@Param("cancelled") FundTransactionStatus cancelled,
                                            @Param("reversed") FundReconciliationStatus reversed);
}
