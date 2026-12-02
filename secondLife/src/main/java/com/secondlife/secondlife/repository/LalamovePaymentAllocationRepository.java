package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.LalamovePaymentAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface LalamovePaymentAllocationRepository extends JpaRepository<LalamovePaymentAllocation, UUID> {

    List<LalamovePaymentAllocation> findByLalamovePaymentIdOrderByCreatedAtAsc(UUID lalamovePaymentId);

    List<LalamovePaymentAllocation> findByLalamovePaymentIdInOrderByCreatedAtAsc(Collection<UUID> lalamovePaymentIds);

    List<LalamovePaymentAllocation> findByShipmentIdOrderByCreatedAtAsc(UUID shipmentId);

    List<LalamovePaymentAllocation> findByShipmentIdInOrderByCreatedAtAsc(Collection<UUID> shipmentIds);

    boolean existsByLalamovePaymentIdAndShipmentId(UUID lalamovePaymentId, UUID shipmentId);

    void deleteByLalamovePaymentId(UUID lalamovePaymentId);

    @Query("""
            SELECT COALESCE(SUM(a.allocatedAmount), 0)
            FROM LalamovePaymentAllocation a
            WHERE a.lalamovePaymentId = :paymentId
            """)
    BigDecimal sumAllocatedByPaymentId(@Param("paymentId") UUID paymentId);

    @Query("""
            SELECT COALESCE(SUM(a.allocatedAmount), 0)
            FROM LalamovePaymentAllocation a, LalamovePayment p
            WHERE a.lalamovePaymentId = p.id
              AND p.status = 'RECORDED'
              AND p.paymentDate >= :from
              AND p.paymentDate < :to
            """)
    BigDecimal sumAllocatedInPaymentRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            SELECT COALESCE(SUM(a.allocatedAmount), 0)
            FROM LalamovePaymentAllocation a, LalamovePayment p
            WHERE a.lalamovePaymentId = p.id
              AND p.status <> 'CANCELLED'
              AND a.shipmentId = :shipmentId
            """)
    BigDecimal sumAllocatedByShipmentId(@Param("shipmentId") UUID shipmentId);

    @Query("""
            SELECT a.shipmentId, COALESCE(SUM(a.allocatedAmount), 0)
            FROM LalamovePaymentAllocation a, LalamovePayment p
            WHERE a.lalamovePaymentId = p.id
              AND p.status = 'RECORDED'
              AND a.shipmentId IN :shipmentIds
            GROUP BY a.shipmentId
            """)
    List<Object[]> sumAllocatedByShipmentIds(@Param("shipmentIds") Collection<UUID> shipmentIds);
}
