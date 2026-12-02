package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.LalamovePayment;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.LalamovePaymentModel;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LalamovePaymentRepository extends JpaRepository<LalamovePayment, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM LalamovePayment p WHERE p.id = :id")
    Optional<LalamovePayment> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            SELECT COALESCE(SUM(p.amount), 0)
            FROM LalamovePayment p
            WHERE p.status = 'RECORDED'
              AND p.paymentDate >= :from
              AND p.paymentDate < :to
            """)
    BigDecimal sumRecordedAmountInRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            SELECT COUNT(p)
            FROM LalamovePayment p
            WHERE p.status = 'RECORDED'
              AND p.reconciliationStatus = :reconciliationStatus
              AND p.paymentDate >= :from
              AND p.paymentDate < :to
            """)
    long countByReconciliationStatusInRange(@Param("reconciliationStatus") FundReconciliationStatus reconciliationStatus,
                                            @Param("from") Instant from,
                                            @Param("to") Instant to);

    @Query("""
            SELECT p
            FROM LalamovePayment p
            WHERE (:model IS NULL OR p.paymentModel = :model)
              AND (:sourceAccountId IS NULL OR p.sourceAccountId = :sourceAccountId)
              AND p.paymentDate >= :from
              AND p.paymentDate < :to
            ORDER BY p.paymentDate DESC, p.createdAt DESC
            """)
    Page<LalamovePayment> searchPayments(@Param("model") LalamovePaymentModel model,
                                         @Param("sourceAccountId") UUID sourceAccountId,
                                         @Param("from") Instant from,
                                         @Param("to") Instant to,
                                         Pageable pageable);

    @Query("""
            SELECT p
            FROM LalamovePayment p
            WHERE p.status = 'RECORDED'
              AND p.paymentDate >= :from
              AND p.paymentDate < :to
            ORDER BY p.paymentDate DESC
            """)
    List<LalamovePayment> findRecordedInRange(@Param("from") Instant from, @Param("to") Instant to);
}
