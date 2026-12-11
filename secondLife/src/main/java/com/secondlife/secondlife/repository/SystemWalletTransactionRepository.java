package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.SystemWalletTransaction;
import com.secondlife.secondlife.enums.SystemWalletTransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface SystemWalletTransactionRepository extends JpaRepository<SystemWalletTransaction, Long> {

    @Query("""
            SELECT COALESCE(SUM(CASE WHEN t.shippingDelta > 0 THEN t.shippingDelta ELSE 0 END), 0) AS credited,
                   COALESCE(SUM(CASE WHEN t.shippingDelta < 0 THEN -t.shippingDelta ELSE 0 END), 0) AS debited
            FROM SystemWalletTransaction t
            """)
    ShippingTotals getShippingTotals();

    @Query(value = """
            SELECT order_id AS "orderId", inspection_order_id AS "inspectionOrderId",
                   SUM(GREATEST(shipping_delta, 0)) AS credited,
                   SUM(GREATEST(-shipping_delta, 0)) AS debited,
                   SUM(shipping_delta) AS amount
            FROM system_wallet_transactions
            WHERE shipping_delta <> 0
            GROUP BY order_id, inspection_order_id
            ORDER BY MAX(created_at) DESC, COALESCE(order_id, inspection_order_id), inspection_order_id NULLS FIRST
            """, countQuery = """
            SELECT COUNT(*) FROM (
                SELECT order_id, inspection_order_id
                FROM system_wallet_transactions
                WHERE shipping_delta <> 0
                GROUP BY order_id, inspection_order_id
            ) shipping_orders
            """, nativeQuery = true)
    Page<ShippingOrderBalance> findShippingOrderBalances(Pageable pageable);

    interface ShippingTotals {
        BigDecimal getCredited();
        BigDecimal getDebited();
    }

    interface ShippingOrderBalance extends ShippingTotals {
        UUID getOrderId();
        UUID getInspectionOrderId();
        BigDecimal getAmount();
    }

    @Query(value = "SELECT COALESCE(SUM(amount), 0) FROM inspection_hub_payouts", nativeQuery = true)
    BigDecimal getTotalHubPaid();

    @Query("""
            SELECT COALESCE(SUM(t.revenueDelta), 0)
            FROM SystemWalletTransaction t
            WHERE t.topupPackagePurchaseId IS NOT NULL OR t.creditPurchaseId IS NOT NULL
            """)
    BigDecimal getPackageRevenueBalance();

    @Query("""
            SELECT COALESCE(SUM(t.revenueDelta), 0)
            FROM SystemWalletTransaction t WHERE t.creditPurchaseId IS NOT NULL
            """)
    BigDecimal getCreditPurchaseRevenueBalance();

    @Query("""
            SELECT COALESCE(SUM(t.revenueDelta), 0)
            FROM SystemWalletTransaction t WHERE t.type = com.secondlife.secondlife.enums.SystemWalletTransactionType.SETTLEMENT
            """)
    BigDecimal getOrderCommissionRevenueBalance();

    @Query("""
            SELECT COALESCE(SUM(t.revenueDelta), 0)
            FROM SystemWalletTransaction t WHERE t.type = com.secondlife.secondlife.enums.SystemWalletTransactionType.INSPECTION_SETTLEMENT
            """)
    BigDecimal getInspectionRetainedRevenueBalance();

    @Query("""
            SELECT COALESCE(SUM(t.unfundedExpense), 0)
            FROM SystemWalletTransaction t
            """)
    BigDecimal getTotalUnfundedExpense();

    @Query("""
            SELECT COALESCE(SUM(t.heldDelta), 0)
            FROM SystemWalletTransaction t WHERE t.inspectionOrderId IS NOT NULL
            """)
    BigDecimal getInspectionHeldBalance();

    @Query("""
            SELECT COALESCE(t.orderId, t.inspectionOrderId) AS orderId,
                   t.inspectionOrderId AS inspectionOrderId, SUM(t.shippingDelta) AS shippingFee
            FROM SystemWalletTransaction t
            WHERE (t.orderId IN :orderIds OR t.inspectionOrderId IN :orderIds)
              AND t.shippingDelta > 0
              AND t.type IN (OPENING_BALANCE, PAYMENT_HOLD, RETURN_SHIPPING_FEE, INSPECTION_HOLD)
            GROUP BY t.orderId, t.inspectionOrderId
            """)
    List<ShippingPayment> findShippingPayments(@Param("orderIds") Collection<UUID> orderIds);

    interface ShippingPayment {
        UUID getOrderId();
        UUID getInspectionOrderId();
        BigDecimal getShippingFee();
    }

    boolean existsByInspectionOrderId(UUID inspectionOrderId);

    boolean existsByShipmentIdAndType(UUID shipmentId, SystemWalletTransactionType type);

    @Query("""
            SELECT COALESCE(SUM(t.heldDelta), 0) AS held, COALESCE(SUM(t.shippingDelta), 0) AS shipping
            FROM SystemWalletTransaction t
            WHERE t.inspectionOrderId = :inspectionOrderId
            """)
    InspectionBalances getInspectionBalances(@Param("inspectionOrderId") UUID inspectionOrderId);

    @Query("""
            SELECT COALESCE(SUM(t.carrierFee - t.unfundedExpense + t.shippingDelta), 0)
            FROM SystemWalletTransaction t
            WHERE t.inspectionOrderId = :inspectionOrderId
              AND t.inspectionEntry = 'FEE_SETTLEMENT'
            """)
    BigDecimal getSettledInspectionOutboundShipping(@Param("inspectionOrderId") UUID inspectionOrderId);

    interface InspectionBalances {
        BigDecimal getHeld();
        BigDecimal getShipping();
    }

    List<SystemWalletTransaction> findByOrderIdOrderByCreatedAtAsc(UUID orderId);

    @Query("""
            SELECT COALESCE(SUM(t.revenueDelta), 0)
            FROM SystemWalletTransaction t
            WHERE t.type = :type
              AND t.createdAt >= :from
              AND t.createdAt < :to
            """)
    BigDecimal sumRevenueDeltaByTypeInRange(@Param("type") SystemWalletTransactionType type,
                                            @Param("from") Instant from,
                                            @Param("to") Instant to);

    @Query("""
            SELECT t
            FROM SystemWalletTransaction t
            WHERE t.type = :type
              AND t.revenueDelta > 0
              AND t.createdAt >= :from
              AND t.createdAt < :to
            ORDER BY t.createdAt DESC
            """)
    List<SystemWalletTransaction> findRevenueEventsByTypeInRange(@Param("type") SystemWalletTransactionType type,
                                                                 @Param("from") Instant from,
                                                                 @Param("to") Instant to);

    @Query("SELECT COALESCE(SUM(t.unfundedExpense), 0) FROM SystemWalletTransaction t WHERE t.unfundedExpense > 0")
    BigDecimal sumTotalUnfundedExpense();
}
