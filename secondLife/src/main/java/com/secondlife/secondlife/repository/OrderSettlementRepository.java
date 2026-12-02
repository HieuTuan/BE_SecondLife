package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.OrderSettlement;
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

public interface OrderSettlementRepository extends JpaRepository<OrderSettlement, UUID> {
    Optional<OrderSettlement> findByOrderId(UUID orderId);

    @Query("""
            SELECT COALESCE(SUM(s.platformCommission), 0)
            FROM OrderSettlement s
            WHERE s.settledAt >= :from
              AND s.settledAt < :to
            """)
    BigDecimal sumPlatformCommissionInRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            SELECT COUNT(s)
            FROM OrderSettlement s
            WHERE s.settledAt >= :from
              AND s.settledAt < :to
            """)
    long countSettledInRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            SELECT s
            FROM OrderSettlement s
            WHERE s.settledAt >= :from
              AND s.settledAt < :to
            ORDER BY s.settledAt DESC, s.id DESC
            """)
    List<OrderSettlement> findAllInRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            SELECT s
            FROM OrderSettlement s
            LEFT JOIN Order o ON o.id = s.orderId
            LEFT JOIN Post p ON p.id = o.post.id
            LEFT JOIN OrderCommissionSnapshot cs ON cs.id = s.commissionSnapshotId
            WHERE s.settledAt >= :from
              AND s.settledAt < :to
              AND (:categoryId IS NULL OR p.categoryId = :categoryId OR cs.categoryId = :categoryId)
              AND (:sellerId IS NULL OR s.sellerId = :sellerId)
              AND (:ruleId IS NULL OR cs.ruleId = :ruleId)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(COALESCE(p.title, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(cs.ruleName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(CAST(s.orderId AS string)) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY s.settledAt DESC, s.id DESC
            """)
    Page<OrderSettlement> searchSettledOrders(@Param("from") Instant from,
                                              @Param("to") Instant to,
                                              @Param("categoryId") UUID categoryId,
                                              @Param("sellerId") UUID sellerId,
                                              @Param("ruleId") UUID ruleId,
                                              @Param("q") String q,
                                              Pageable pageable);
}
