package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.TopupPackagePurchase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TopupPackagePurchaseRepository extends JpaRepository<TopupPackagePurchase, UUID> {
    Optional<TopupPackagePurchase> findByUserIdAndRequestId(UUID userId, UUID requestId);
    Optional<TopupPackagePurchase> findByIdAndUserId(UUID id, UUID userId);
    Page<TopupPackagePurchase> findByUserId(UUID userId, Pageable pageable);

    @Query("""
            SELECT COALESCE(SUM(p.price), 0)
            FROM TopupPackagePurchase p
            WHERE p.createdAt >= :from
              AND p.createdAt < :to
            """)
    BigDecimal sumPriceInRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            SELECT p
            FROM TopupPackagePurchase p
            WHERE p.createdAt >= :from
              AND p.createdAt < :to
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    List<TopupPackagePurchase> findAllInRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            SELECT p
            FROM TopupPackagePurchase p
            WHERE p.createdAt >= :from
              AND p.createdAt < :to
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    Page<TopupPackagePurchase> findPageInRange(@Param("from") Instant from, @Param("to") Instant to, Pageable pageable);
}
