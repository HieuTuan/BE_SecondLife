package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.CreditPurchase;
import com.secondlife.secondlife.enums.CreditPurchaseStatus;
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

public interface CreditPurchaseRepository extends JpaRepository<CreditPurchase, UUID> {
    Page<CreditPurchase> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from CreditPurchase p where p.id = :id")
    Optional<CreditPurchase> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            SELECT COALESCE(SUM(p.finalFee), 0)
            FROM CreditPurchase p
            WHERE p.status = :status
              AND COALESCE(p.paidAt, p.createdAt) >= :from
              AND COALESCE(p.paidAt, p.createdAt) < :to
            """)
    BigDecimal sumFinalFeeByStatusInRange(@Param("status") CreditPurchaseStatus status,
                                          @Param("from") Instant from,
                                          @Param("to") Instant to);

    @Query("""
            SELECT p
            FROM CreditPurchase p
            WHERE p.status = :status
              AND COALESCE(p.paidAt, p.createdAt) >= :from
              AND COALESCE(p.paidAt, p.createdAt) < :to
            ORDER BY COALESCE(p.paidAt, p.createdAt) DESC, p.id DESC
            """)
    List<CreditPurchase> findAllByStatusInRange(@Param("status") CreditPurchaseStatus status,
                                                @Param("from") Instant from,
                                                @Param("to") Instant to);

    @Query("""
            SELECT p
            FROM CreditPurchase p
            WHERE p.status = :status
              AND COALESCE(p.paidAt, p.createdAt) >= :from
              AND COALESCE(p.paidAt, p.createdAt) < :to
            ORDER BY COALESCE(p.paidAt, p.createdAt) DESC, p.id DESC
            """)
    Page<CreditPurchase> findPageByStatusInRange(@Param("status") CreditPurchaseStatus status,
                                                 @Param("from") Instant from,
                                                 @Param("to") Instant to,
                                                 Pageable pageable);
}
