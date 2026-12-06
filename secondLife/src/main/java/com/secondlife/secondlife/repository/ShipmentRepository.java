package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.config.JpaRepositoryConfiguration.RefreshOperations;
import com.secondlife.secondlife.entity.Shipment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface ShipmentRepository extends JpaRepository<Shipment,UUID>, RefreshOperations {
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select s from Shipment s where s.id=:id")
    Optional<Shipment> findByIdForUpdate(@Param("id") UUID id);
    List<Shipment> findByOrderIdOrderByCreatedAtAsc(UUID id);
    List<Shipment> findByInspectionOrderIdOrderByCreatedAtAsc(UUID id);
    @Query("""
            select s from Shipment s
            where s.inspectionOrderId = :inspectionId
               or (s.inspectionOrderId is null and s.orderId = :orderId and s.leg = 'CENTER_TO_BUYER')
            order by s.createdAt, s.id
            """)
    List<Shipment> findInspectionRoute(@Param("inspectionId") UUID inspectionId, @Param("orderId") UUID orderId);

    boolean existsByInspectionOrderIdAndLegAndCashConfirmedAtIsNotNull(UUID inspectionOrderId, String leg);

    Optional<Shipment> findByOrderCode(String code);
    Optional<Shipment> findByProviderAndOrderCode(String provider, String code);
    Optional<Shipment> findByClientOrderCode(String code);
    boolean existsByOrderId(UUID id);

    // Serialize claims across application instances sharing the shipping database.
    @Query(value = "SELECT pg_try_advisory_xact_lock(586112145, 3)", nativeQuery = true)
    boolean tryLockLalamoveStatusPolling();

    boolean existsByLalamoveStatusCheckedAtAfter(Instant cutoff);

    @Query(value = """
            SELECT * FROM shipments s
            WHERE s.provider = 'LALAMOVE'
              AND s.order_code IS NOT NULL
              AND s.status IN ('READY_TO_PICK', 'ASSIGNED', 'PICKED')
              AND s.created_at >= :oldest
              AND COALESCE(s.lalamove_status_checked_at, s.created_at) <= :dueBefore
              AND (s.last_reconciled_at IS NULL OR s.last_reconciled_at <= :dueBefore)
            ORDER BY COALESCE(s.lalamove_status_checked_at, s.created_at), s.id
            LIMIT 1 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<Shipment> findDueLalamoveStatusCheck(@Param("oldest") Instant oldest,
                                                @Param("dueBefore") Instant dueBefore);

    @Query(value = """
            SELECT s.id FROM shipments s
            JOIN user_reports r ON r.id = s.report_id AND r.return_shipment_id = s.id AND r.order_id = s.order_id
            JOIN orders o ON o.id = s.order_id
            WHERE s.leg = 'BUYER_TO_SELLER' AND s.status = 'DELIVERED' AND s.delivered_at IS NOT NULL
              AND r.status = 'CONFIRMED' AND r.resolution_action = 'RETURN_AND_REFUND'
              AND r.return_approved_at IS NOT NULL AND r.refunded_at IS NULL
              AND o.status = 'DELIVERED' AND o.escrow_status = 'FROZEN'
              AND (CAST(:afterId AS uuid) IS NULL OR s.id > :afterId)
            ORDER BY s.id
            """, nativeQuery = true)
    List<UUID> findDeliveredDisputeReturns(@Param("afterId") UUID afterId, Pageable pageable);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM shipments WHERE order_id=:orderId AND leg='BUYER_TO_SELLER')", nativeQuery = true)
    boolean hasReturnShipment(@Param("orderId") UUID orderId);

    @Query("""
            select count(s) > 0 from Shipment s
            where s.sellerId = :sellerId
              and s.status not in ('DELIVERED', 'COMPLETED', 'CANCELLED', 'CANCELED', 'FAILED', 'REJECTED', 'EXPIRED')
            """)
    boolean hasInFlightSellerShipment(@Param("sellerId") UUID sellerId);

    @Query("""
            SELECT COALESCE(SUM(COALESCE(s.actualFee, s.quotedFee, 0)), 0)
            FROM Shipment s
            WHERE UPPER(s.provider) = 'LALAMOVE'
              AND s.cashPayerId IS NULL
              AND s.status NOT IN ('CANCELLED', 'CANCELED', 'FAILED', 'REJECTED', 'EXPIRED')
              AND s.createdAt >= :from
              AND s.createdAt < :to
            """)
    BigDecimal sumLalamoveEffectiveFeeInRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            SELECT s
            FROM Shipment s
            WHERE UPPER(s.provider) = 'LALAMOVE'
              AND s.cashPayerId IS NULL
              AND s.status NOT IN ('CANCELLED', 'CANCELED', 'FAILED', 'REJECTED', 'EXPIRED')
              AND (:status IS NULL OR :status = '' OR UPPER(s.status) = UPPER(:status))
              AND (:leg IS NULL OR :leg = '' OR UPPER(s.leg) = UPPER(:leg))
              AND (:paymentState IS NULL OR :paymentState = ''
                   OR (UPPER(:paymentState) = 'PAID'
                       AND COALESCE(s.actualFee, s.quotedFee, 0) > 0
                       AND COALESCE((SELECT SUM(a.allocatedAmount)
                                     FROM LalamovePaymentAllocation a, LalamovePayment p
                                     WHERE a.lalamovePaymentId = p.id
                                       AND UPPER(p.status) = 'RECORDED'
                                       AND a.shipmentId = s.id), 0) >= COALESCE(s.actualFee, s.quotedFee, 0))
                   OR (UPPER(:paymentState) = 'PARTIALLY_PAID'
                       AND COALESCE((SELECT SUM(a.allocatedAmount)
                                     FROM LalamovePaymentAllocation a, LalamovePayment p
                                     WHERE a.lalamovePaymentId = p.id
                                       AND UPPER(p.status) = 'RECORDED'
                                       AND a.shipmentId = s.id), 0) > 0
                       AND (COALESCE(s.actualFee, s.quotedFee, 0) <= 0
                            OR COALESCE((SELECT SUM(a.allocatedAmount)
                                         FROM LalamovePaymentAllocation a, LalamovePayment p
                                         WHERE a.lalamovePaymentId = p.id
                                           AND UPPER(p.status) = 'RECORDED'
                                           AND a.shipmentId = s.id), 0) < COALESCE(s.actualFee, s.quotedFee, 0)))
                   OR (UPPER(:paymentState) = 'UNPAID'
                       AND COALESCE((SELECT SUM(a.allocatedAmount)
                                     FROM LalamovePaymentAllocation a, LalamovePayment p
                                     WHERE a.lalamovePaymentId = p.id
                                       AND UPPER(p.status) = 'RECORDED'
                                       AND a.shipmentId = s.id), 0) <= 0))
              AND (:q IS NULL OR :q = ''
                   OR LOWER(COALESCE(s.orderCode, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(s.clientOrderCode, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(CAST(s.orderId AS string)) LIKE LOWER(CONCAT('%', :q, '%')))
              AND s.createdAt >= :from
              AND s.createdAt < :to
            ORDER BY s.createdAt DESC, s.id DESC
            """)
    Page<Shipment> searchLalamoveShipments(@Param("status") String status,
                                           @Param("leg") String leg,
                                           @Param("paymentState") String paymentState,
                                           @Param("q") String q,
                                           @Param("from") Instant from,
                                           @Param("to") Instant to,
                                           Pageable pageable);

    @Query("""
            SELECT s
            FROM Shipment s
            WHERE UPPER(s.provider) = 'LALAMOVE'
              AND UPPER(s.status) IN ('DELIVERED', 'COMPLETED')
              AND s.cashPayerId IS NULL
              AND (s.orderId IS NOT NULL OR s.inspectionOrderId IS NOT NULL)
              AND COALESCE(s.actualFee, s.quotedFee, 0) > 0
              AND NOT EXISTS (
                  SELECT 1 FROM SystemWalletTransaction t
                  WHERE t.shipmentId = s.id
                    AND t.type = com.secondlife.secondlife.enums.SystemWalletTransactionType.LALAMOVE_SETTLEMENT
              )
              AND (:leg IS NULL OR :leg = '' OR UPPER(s.leg) = UPPER(:leg))
              AND (:q IS NULL OR :q = ''
                   OR LOWER(COALESCE(s.orderCode, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(s.clientOrderCode, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(CAST(COALESCE(s.orderId, s.inspectionOrderId) AS string)) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY COALESCE(s.deliveredAt, s.createdAt) DESC, s.id DESC
            """)
    Page<Shipment> findPendingSystemWalletLalamoveSettlements(@Param("leg") String leg,
                                                              @Param("q") String q,
                                                              Pageable pageable);

    @Query("""
            SELECT s FROM Shipment s
            WHERE UPPER(s.provider) = 'LALAMOVE'
              AND (s.orderId IN :orderIds OR s.inspectionOrderId IN :orderIds)
            ORDER BY s.createdAt DESC, s.id DESC
            """)
    List<Shipment> findLalamoveShipmentsByOrderIds(@Param("orderIds") Collection<UUID> orderIds);

}
